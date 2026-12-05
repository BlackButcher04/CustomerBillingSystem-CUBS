package com.cubs.sales.transfer;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.NumberGenerator;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleRepository;
import com.cubs.sales.document.DocumentLineItem;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Transferring a quotation into cash sales — use case CUBS_13.
 *
 * <p>This is the arithmetic centre of the system. A transfer takes part or all of a quotation's
 * remaining quantities, creates exactly one cash sale from them (CUBS_13 constraint), and reduces
 * what the quotation still has available.</p>
 *
 * <p>The quotation itself is never deleted: CUBS_13 rule says it is kept for the audit trail and
 * the sales history.</p>
 */
@Service
public class TransferService {

    /** One line the user wants to transfer, with the quantity to move. */
    public record Line(Integer lineItemId, Integer quantity) {
    }

    public record PreviewLine(Integer lineItemId, String description, Integer remainingBefore,
                              Integer quantity, BigDecimal unitPrice, BigDecimal amount) {
    }

    public record Preview(BigDecimal total, List<PreviewLine> lines) {
    }

    private final QuotationRepository quotations;
    private final CashSaleRepository cashSales;
    private final QuotationTransferRepository transfers;
    private final NumberGenerator numbers;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public TransferService(QuotationRepository quotations, CashSaleRepository cashSales,
                           QuotationTransferRepository transfers, NumberGenerator numbers,
                           AuditService audit, SessionContext session, Clock clock) {
        this.quotations = quotations;
        this.cashSales = cashSales;
        this.transfers = transfers;
        this.numbers = numbers;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    /** CUBS_13 step 5: what the new cash sale would contain, before confirming. */
    @Transactional(readOnly = true)
    public Preview preview(Integer quotationId, TransferMode mode, List<Line> lines) {
        Quotation quotation = load(quotationId);
        return resolve(quotation, mode, lines).toPreview();
    }

    @Transactional
    public CashSale transfer(Integer quotationId, TransferMode mode, List<Line> lines) {
        Quotation quotation = load(quotationId);
        Resolved resolved = resolve(quotation, mode, lines);

        LocalDate today = LocalDate.now(clock);
        Integer actorId = session.require().userId();
        String number = numbers.next(DocumentType.CASH_SALE);

        // One cash sale per transfer (CUBS_13 constraint).
        CashSale sale = new CashSale();
        sale.setDocumentNumber(number);
        sale.setDocumentDate(today);
        sale.setCustomer(quotation.getCustomer());
        // Carry the quotation snapshot so the bill prints exactly as the quotation did.
        sale.applyCustomerSnapshot(quotation.getCustomerName(), quotation.getCustomerAddress(),
                quotation.getCustomerAttention());
        sale.setSourceQuotationId(quotation.getDocumentId());
        sale.setStatus(SalesDocumentStatus.CASH_SALES);
        sale.setCreatedBy(actorId);
        sale.setCreatedAt(LocalDateTime.now(clock));

        for (ResolvedLine line : resolved.lines) {
            DocumentLineItem copied = new DocumentLineItem();
            copied.setDescription(line.source.getDescription());
            copied.setUom(line.source.getUom());
            copied.setQuantity(line.quantity);
            copied.setUnitPrice(line.source.getUnitPrice());
            copied.setTransferredQty(0);
            copied.setRemainingQty(line.quantity);
            copied.recalculateTotal();
            sale.addItem(copied);
        }
        sale.recalculateTotals();
        sale.setOutstandingAmount(sale.getTotalAmount());
        cashSales.save(sale);

        // Reduce what the quotation still has available, on the same lines.
        for (ResolvedLine line : resolved.lines) {
            line.source.setTransferredQty(line.source.getTransferredQty() + line.quantity);
            line.source.setRemainingQty(line.source.getRemainingQty() - line.quantity);
        }
        quotation.setStatus(anyRemaining(quotation)
                ? SalesDocumentStatus.PARTIALLY_TRANSFERRED
                : SalesDocumentStatus.TRANSFERRED);
        quotation.setUpdatedAt(LocalDateTime.now(clock));
        quotations.save(quotation);

        QuotationTransfer record = new QuotationTransfer();
        record.setQuotationId(quotation.getDocumentId());
        record.setCashSaleId(sale.getDocumentId());
        record.setTransferDate(today);
        record.setTransferMode(mode);
        record.setTotalAmount(resolved.total());
        record.setCreatedBy(actorId);
        record.setCreatedAt(LocalDateTime.now(clock));
        for (ResolvedLine line : resolved.lines) {
            QuotationTransferItem item = new QuotationTransferItem();
            item.setQuotationLineItemId(line.source.getLineItemId());
            item.setQuantity(line.quantity);
            item.setUnitPrice(line.source.getUnitPrice());
            item.setAmount(line.amount());
            record.addItem(item);
        }
        transfers.save(record);

        audit.record(AuditEvent.of(ModuleCode.QUOTATION, AuditAction.DOCUMENT_UPDATED)
                .description("Transferred quotation " + quotation.getDocumentNumber()
                        + " to cash sale " + number)
                .document(DocumentType.CASH_SALE.name(), sale.getDocumentId(), number)
                .oldValues("quotation_status=" + SalesDocumentStatus.QUOTATION)
                .newValues("quotation_status=" + quotation.getStatus()
                        + ", transferred=" + resolved.total()
                        + ", mode=" + mode.label()));

        return sale;
    }

    /** The recorded transfers of a quotation, for the detail screen. */
    @Transactional(readOnly = true)
    public List<QuotationTransfer> historyOf(Integer quotationId) {
        return transfers.findByQuotationIdOrderByTransferIdAsc(quotationId);
    }

    // ------------------------------------------------------------------ resolution

    private record ResolvedLine(DocumentLineItem source, int quantity, BigDecimal amount) {
    }

    private record Resolved(List<ResolvedLine> lines, Quotation quotation) {

        BigDecimal total() {
            return lines.stream()
                    .map(ResolvedLine::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        Preview toPreview() {
            List<PreviewLine> previewLines = lines.stream()
                    .map(line -> new PreviewLine(
                            line.source.getLineItemId(),
                            line.source.getDescription(),
                            line.source.getRemainingQty(),
                            line.quantity,
                            line.source.getUnitPrice(),
                            line.amount()))
                    .toList();
            return new Preview(total(), previewLines);
        }
    }

    private Resolved resolve(Quotation quotation, TransferMode mode, List<Line> requested) {
        if (quotation.isDeleted()) {
            throw new CubsException(ErrorCode.QUOTATION_ALREADY_TRANSFERRED);
        }
        // CUBS_13 rule: transferable only while QUOTATION or PARTIALLY_TRANSFERRED.
        if (!quotation.getStatus().allowsQuotationEdit()
                && quotation.getStatus() != SalesDocumentStatus.PARTIALLY_TRANSFERRED) {
            throw new CubsException(ErrorCode.QUOTATION_ALREADY_TRANSFERRED);
        }
        if (!anyRemaining(quotation)) {
            // E-2: "This quotation has already been transferred".
            throw new CubsException(ErrorCode.QUOTATION_ALREADY_TRANSFERRED);
        }

        List<ResolvedLine> resolved = new ArrayList<>();

        if (mode == TransferMode.WHOLE) {
            for (DocumentLineItem item : quotation.getItems()) {
                if (item.getRemainingQty() != null && item.getRemainingQty() > 0) {
                    resolved.add(asLine(item, item.getRemainingQty()));
                }
            }
        } else {
            for (Line line : requested == null ? List.<Line>of() : requested) {
                DocumentLineItem item = quotation.getItems().stream()
                        .filter(candidate -> candidate.getLineItemId().equals(line.lineItemId()))
                        .findFirst()
                        .orElseThrow(() -> new CubsException(ErrorCode.TRANSFER_QUANTITY_INVALID,
                                "That line does not belong to this quotation."));

                int quantity = line.quantity() == null ? 0 : line.quantity();
                // E-1: "The transferred quantity must be greater than zero and must not exceed
                // the remaining quantity".
                if (quantity <= 0 || quantity > item.getRemainingQty()) {
                    throw new CubsException(ErrorCode.TRANSFER_QUANTITY_INVALID);
                }
                resolved.add(asLine(item, quantity));
            }
        }

        if (resolved.isEmpty()) {
            throw new CubsException(ErrorCode.TRANSFER_QUANTITY_INVALID);
        }
        return new Resolved(resolved, quotation);
    }

    private ResolvedLine asLine(DocumentLineItem item, int quantity) {
        BigDecimal amount = item.getUnitPrice()
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
        return new ResolvedLine(item, quantity, amount);
    }

    private boolean anyRemaining(Quotation quotation) {
        return quotation.getItems().stream()
                .anyMatch(item -> item.getRemainingQty() != null && item.getRemainingQty() > 0);
    }

    private Quotation load(Integer quotationId) {
        return quotations.findById(quotationId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The quotation no longer exists."));
    }

    /** One line of provenance: a transfer, and the two documents it connects. */
    public record Link(String quotationNumber, String cashSaleNumber, LocalDate transferDate,
                       BigDecimal amount) {
    }

    /** The bills a quotation produced, newest first. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public java.util.List<Link> transfersOf(Integer quotationId) {
        Quotation quotation = quotations.findById(quotationId).orElse(null);
        if (quotation == null) {
            return java.util.List.of();
        }
        java.util.List<Link> links = new java.util.ArrayList<>();
        for (QuotationTransfer transfer : transfers.findByQuotationIdOrderByCreatedAtDesc(quotationId)) {
            String saleNumber = transfer.getCashSaleId() == null
                    ? null
                    : cashSales.findById(transfer.getCashSaleId())
                            .map(sale -> sale.getDocumentNumber())
                            .orElse(null);
            links.add(new Link(quotation.getDocumentNumber(), saleNumber,
                    transfer.getTransferDate(), transfer.getTotalAmount()));
        }
        return links;
    }

    /** Where a cash sale came from, or null when it was entered by hand. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Link originOf(Integer cashSaleId) {
        return transfers.findFirstByCashSaleIdOrderByCreatedAtDesc(cashSaleId)
                .map(transfer -> {
                    String quotationNumber = quotations.findById(transfer.getQuotationId())
                            .map(document -> document.getDocumentNumber())
                            .orElse(null);
                    String saleNumber = cashSales.findById(cashSaleId)
                            .map(sale -> sale.getDocumentNumber())
                            .orElse(null);
                    return new Link(quotationNumber, saleNumber,
                            transfer.getTransferDate(), transfer.getTotalAmount());
                })
                .orElse(null);
    }}
