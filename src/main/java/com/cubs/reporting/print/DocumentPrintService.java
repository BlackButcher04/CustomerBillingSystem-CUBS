package com.cubs.reporting.print;

import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Formats;
import com.cubs.masterdata.companyprofile.CompanyProfile;
import com.cubs.masterdata.companyprofile.CompanyProfileService;
import com.cubs.reporting.history.SalesHistoryRow;
import com.cubs.reporting.history.SalesHistoryService;
import com.cubs.reporting.template.PaperSize;
import com.cubs.reporting.template.ReportField;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.DocumentLineItem;
import com.cubs.sales.document.SalesDocument;
import com.cubs.sales.payment.Payment;
import com.cubs.sales.payment.PaymentKnockoff;
import com.cubs.sales.payment.PaymentService;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Turns a document, receipt or report into a PDF using the layout in force.
 *
 * <p>Every render records a {@link DocumentPrintSnapshot}, which is what makes CUBS_14's rule
 * true: a document printed earlier keeps the layout it was printed with, even after the template
 * is edited or reset.</p>
 */
@Service
public class DocumentPrintService {

    /** Fields that describe one line rather than the document as a whole. */
    private static final Set<String> LINE_FIELDS = Set.of(
            "description", "uom", "quantity", "unitPrice", "totalPrice",
            "billNumber", "knockedOff", "remaining");

    private final PdfDocumentRenderer renderer;
    private final SimpleLayoutRenderer simple;
    private final ReportTemplateService templates;
    private final CompanyProfileService companyProfile;
    private final QuotationService quotations;
    private final CashSaleService cashSales;
    private final PaymentService payments;
    private final SalesHistoryService history;
    private final DocumentPrintSnapshotRepository snapshots;
    private final SessionContext session;
    private final Clock clock;

    public DocumentPrintService(PdfDocumentRenderer renderer, SimpleLayoutRenderer simple,
                                  ReportTemplateService templates,
                                CompanyProfileService companyProfile, QuotationService quotations,
                                CashSaleService cashSales, PaymentService payments,
                                SalesHistoryService history,
                                DocumentPrintSnapshotRepository snapshots,
                                SessionContext session, Clock clock) {
        this.renderer = renderer;
        this.simple = simple;
        this.templates = templates;
        this.companyProfile = companyProfile;
        this.quotations = quotations;
        this.cashSales = cashSales;
        this.payments = payments;
        this.history = history;
        this.snapshots = snapshots;
        this.session = session;
        this.clock = clock;
    }

    /** Prints with an explicitly chosen format instead of the user's default. */
    public Path printQuotation(Integer documentId, Path target, Integer templateId) throws IOException {
        return withFormat(templateId, () -> printQuotation(documentId, target));
    }

    public Path previewQuotation(Integer documentId, Integer templateId) throws IOException {
        return withFormat(templateId, () -> previewQuotation(documentId));
    }

    public Path printCashSale(Integer documentId, Path target, Integer templateId) throws IOException {
        return withFormat(templateId, () -> printCashSale(documentId, target));
    }

    public Path previewCashSale(Integer documentId, Integer templateId) throws IOException {
        return withFormat(templateId, () -> previewCashSale(documentId));
    }

    public Path printReceipt(Integer paymentId, Path target, Integer templateId) throws IOException {
        return withFormat(templateId, () -> printReceipt(paymentId, target));
    }

    public Path previewReceipt(Integer paymentId, Integer templateId) throws IOException {
        return withFormat(templateId, () -> previewReceipt(paymentId));
    }

    /** Runs one print inside the chosen format, then puts the default back. */
    private Path withFormat(Integer templateId, IoCall call) throws IOException {
        Integer previous = chosenFormatId.get();
        try {
            if (templateId != null) {
                chosenFormatId.set(templateId);
            }
            return call.run();
        } finally {
            if (previous == null) {
                chosenFormatId.remove();
            } else {
                chosenFormatId.set(previous);
            }
        }
    }

    @FunctionalInterface
    private interface IoCall {
        Path run() throws IOException;
    }
    @Transactional
    public Path printQuotation(Integer documentId, Path target) throws IOException {
        return renderQuotation(documentId, target, true);
    }

    /** A preview is a look, not a print: the layout is rendered and no snapshot is recorded. */
    @Transactional
    public Path previewQuotation(Integer documentId) throws IOException {
        return renderQuotation(documentId, tempPdf(), false);
    }

    /** The official receipt: who paid, what for, and the bills the money settled. */
    private SimpleLayoutRenderer.Content receiptContent(Payment payment, CompanyProfile company) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("", nullToEmpty(payment.getCustomer().getCustomerName()),
                Formats.amount(payment.getAmount())));

        List<List<String>> detail = new ArrayList<>();
        for (var knockoff : payments.knockoffsOf(payment.getPaymentId())) {
            CashSale bill = cashSales.load(knockoff.getCashSaleId());
            detail.add(List.of(
                    nullToEmpty(bill.getDocumentNumber()),
                    Formats.date(bill.getDocumentDate()),
                    Formats.amount(bill.getTotalAmount()),
                    Formats.amount(knockoff.getKnockedOffAmount())));
        }

        return new SimpleLayoutRenderer.Content(
                company.getCompanyName(), company.getRegistrationNumber(), company.getAddress(),
                company.getPhoneNumber(), company.getEmail(), company.getLogoData(),
                "Official Receipt", payment.getDocumentNumber(),
                payment.getCustomer() == null ? "" : payment.getCustomer().getCustomerName(),
                payment.getCustomer() == null ? "" : nullToEmpty(payment.getCustomer().getAddress()), "", "", "",
                List.of(), List.of(
                    new SimpleLayoutRenderer.Meta("Date", Formats.date(payment.getPaymentDate())),
                    new SimpleLayoutRenderer.Meta("Received In",
                            payment.getPaymentType() == null ? "" : payment.getPaymentType().getTypeName()),
                    new SimpleLayoutRenderer.Meta("Page", "1 of 1")),
                "",
                List.of("A/C", "Description", "Amount (RM)"),
                rows,
                List.of("Doc No.", "Doc Date", "Org. Amt (RM)", "Paid Amt (RM)"),
                detail,
                "Total (RM)", Formats.amount(payment.getAmount()),
                AmountInWords.ringgit(payment.getAmount()),
                List.of(),
                "N.B. Validity of This Receipt, Subject to Clearing of Cheque.",
                "", "",
                "", "For " + nullToEmpty(company.getCompanyName()), "");
    }
    /** True when the chosen format is one of the simple trade layouts. */
    private boolean simpleLayout(ReportTemplateKey key) {
        ReportTemplate template = effective(key);
        return template.getTemplateName() != null
                && template.getTemplateName().toLowerCase(java.util.Locale.ROOT).startsWith("simple");
    }

    /** The simple cash sale, on A4 or the half page depending on the chosen format. */
    @Transactional
    public Path printSimpleCashSale(Integer documentId, Path target) throws IOException {
        CashSale sale = cashSales.load(documentId);
        CompanyProfile company = companyProfile.get();
        boolean half = effective(ReportTemplateKey.CASH_SALE).getTemplateName() != null
                && effective(ReportTemplateKey.CASH_SALE).getTemplateName().toLowerCase(java.util.Locale.ROOT).contains("half");
        PaperSize paper = half ? PaperSize.A5 : PaperSize.A4;
        int pages = simple.render(paper, cashSaleContent(sale, company, half), target);
        recordSimpleSnapshot(ReportTemplateKey.CASH_SALE, documentId, null, target, pages);
        return target;
    }

    private SimpleLayoutRenderer.Content cashSaleContent(CashSale sale, CompanyProfile company, boolean half) {
        List<List<String>> rows = new ArrayList<>();
        for (DocumentLineItem item : sale.getItems()) {
            rows.add(List.of(
                    String.valueOf(item.getLineNo()),
                    nullToEmpty(item.getDescription()),
                    quantityWithUom(item),
                    Formats.amount(item.getUnitPrice()),
                    "",
                    Formats.amount(item.getTotalPrice())));
        }
        String fromDoc = "";
        if (sale.getSourceQuotationId() != null) {
            fromDoc = quotations.load(sale.getSourceQuotationId()).getDocumentNumber();
        }

        List<SimpleLayoutRenderer.Meta> right = half
                ? List.of(
                    new SimpleLayoutRenderer.Meta("Date", Formats.date(sale.getDocumentDate())),
                    new SimpleLayoutRenderer.Meta("Currency", "MYR"),
                    new SimpleLayoutRenderer.Meta("Page", "1 of 1"))
                : List.of(
                    new SimpleLayoutRenderer.Meta("Your Ref", nullToEmpty(sale.getRef1())),
                    new SimpleLayoutRenderer.Meta("From Doc No", fromDoc),
                    new SimpleLayoutRenderer.Meta("Terms", nullToEmpty(sale.getPaymentTerms())),
                    new SimpleLayoutRenderer.Meta("Date", Formats.date(sale.getDocumentDate())),
                    new SimpleLayoutRenderer.Meta("Page", "1 of 1"));

        String signatureLeft = half
                ? "Authorised Signature\n" + nullToEmpty(company.getCompanyName())
                    + (company.getRegistrationNumber() == null ? "" : " (" + company.getRegistrationNumber() + ")")
                : nullToEmpty(sale.getPaymentTerms()) == null ? "" : "Authorised Signature";
        String signatureRight = half ? "Customer Company Stamp & Signature" : "";

        return new SimpleLayoutRenderer.Content(
                company.getCompanyName(), company.getRegistrationNumber(), company.getAddress(),
                company.getPhoneNumber(), company.getEmail(), company.getLogoData(),
                "CASH SALES", sale.getDocumentNumber(),
                sale.displayCustomerName(), sale.displayCustomerAddress(),
                sale.displayCustomerAttention(), "", "",
                List.of(), right,
                "",
                half ? List.of("Item", "Description", "Qty", "Price/Unit (RM)", "Disc", "Total (RM)")
                     : List.of("Item", "Description", "Qty", "Price/Unit (RM)", "Discount", "Amount (RM)"),
                rows, List.of(), List.of(),
                half ? "Total Payable (RM)" : "Total (RM)",
                Formats.amount(sale.getTotalAmount()),
                AmountInWords.ringgit(sale.getTotalAmount()),
                List.of(),
                nullToEmpty(sale.getNotesText()),
                "", "",
                signatureLeft, signatureRight, "");
    }
    /** The simple quotation: letterhead, party block, lines, typed terms, two signatures. */
    @Transactional
    public Path printSimpleQuotation(Integer documentId, Path target) throws IOException {
        Quotation quotation = quotations.load(documentId);
        CompanyProfile company = companyProfile.get();
        int pages = simple.render(PaperSize.A4, quotationContent(quotation, company), target);
        recordSimpleSnapshot(ReportTemplateKey.QUOTATION, documentId, null, target, pages);
        return target;
    }

    /** Quantity and unit together, the way a trade document reads it: "2 UNIT". */
    private String quantityWithUom(DocumentLineItem item) {
        String quantity = item.getQuantity() == null ? "" : String.valueOf(item.getQuantity());
        String uom = item.getUom() == null ? "" : item.getUom().trim();
        return uom.isEmpty() ? quantity : quantity + " " + uom;
    }
    private SimpleLayoutRenderer.Content quotationContent(Quotation quotation, CompanyProfile company) {
        List<List<String>> rows = new ArrayList<>();
        for (DocumentLineItem item : quotation.getItems()) {
            rows.add(List.of(
                    String.valueOf(item.getLineNo()),
                    nullToEmpty(item.getDescription()),
                    quantityWithUom(item),
                    Formats.amount(item.getUnitPrice()),
                    "",
                    Formats.amount(item.getTotalPrice())));
        }
        List<SimpleLayoutRenderer.Meta> right = List.of(
                new SimpleLayoutRenderer.Meta("Your Ref", nullToEmpty(quotation.getRef1())),
                new SimpleLayoutRenderer.Meta("Our Ref", nullToEmpty(quotation.getRef2())),
                new SimpleLayoutRenderer.Meta("Date", Formats.date(quotation.getDocumentDate())),
                new SimpleLayoutRenderer.Meta("Page", "1 of 1"));
        List<SimpleLayoutRenderer.Meta> terms = List.of(
                new SimpleLayoutRenderer.Meta("Validity", nullToEmpty(quotation.getValidityText())),
                new SimpleLayoutRenderer.Meta("Delivery Term", nullToEmpty(quotation.getDeliveryTerms())),
                new SimpleLayoutRenderer.Meta("Payment Term", nullToEmpty(quotation.getPaymentTerms())));
        return new SimpleLayoutRenderer.Content(
                company.getCompanyName(), company.getRegistrationNumber(), company.getAddress(),
                company.getPhoneNumber(), company.getEmail(), company.getLogoData(),
                "QUOTATION", quotation.getDocumentNumber(),
                quotation.displayCustomerName(), quotation.displayCustomerAddress(),
                quotation.displayCustomerAttention(), "", "",
                List.of(), right,
                "Thank you for your inquiry. We are pleased to submit our quote as follows:",
                List.of("Item", "Description", "Qty", "Unit Price (RM)", "Disc", "Amount (RM)"),
                rows, List.of(), List.of(),
                "Total (RM)", Formats.amount(quotation.getTotalAmount()), "",
                terms, nullToEmpty(quotation.getNotesText()),
                "We hope that our quotation is favourable to you and looking forward to receive your valued orders in due course.\nThank and regards.\nYours faithfully,",
                "We confirm the order by accepting the terms & conditions stated above.",
                "", "Person incharge :\nDate :", "");
    }

    /** A print still leaves a snapshot, so the layout can be identified later. */
    private void recordSimpleSnapshot(ReportTemplateKey key, Integer documentId, Integer paymentId,
                                      Path target, int pages) {
        PdfDocumentRenderer.PrintRequest request = new PdfDocumentRenderer.PrintRequest(
                PaperSize.A4, key.label(), "", "", companyProfile.get(), List.of(), List.of(),
                List.of(), List.of());
        recordSnapshot(key, request, documentId, paymentId, target, pages);
    }

    private Path renderQuotation(Integer documentId, Path target, boolean snapshot) throws IOException {
        Quotation quotation = quotations.load(documentId);
        if (simpleLayout(ReportTemplateKey.QUOTATION)) {
            int pages = simple.render(PaperSize.A4, quotationContent(quotation, companyProfile.get()), target);
            if (snapshot) {
                recordSimpleSnapshot(ReportTemplateKey.QUOTATION, documentId, null, target, pages);
            }
            return target;
        }
        PdfDocumentRenderer.PrintRequest request = documentRequest(quotation, ReportTemplateKey.QUOTATION);
        return snapshot
                ? print(ReportTemplateKey.QUOTATION, request, documentId, null, target)
                : renderDocumentOnly(request, target);
    }

    @Transactional
    public Path printCashSale(Integer documentId, Path target) throws IOException {
        return renderCashSale(documentId, target, true);
    }

    @Transactional
    public Path previewCashSale(Integer documentId) throws IOException {
        return renderCashSale(documentId, tempPdf(), false);
    }

    private Path renderCashSale(Integer documentId, Path target, boolean snapshot) throws IOException {
        CashSale sale = cashSales.load(documentId);
        if (simpleLayout(ReportTemplateKey.CASH_SALE)) {
            String name = effective(ReportTemplateKey.CASH_SALE).getTemplateName();
            boolean half = name != null && name.toLowerCase(java.util.Locale.ROOT).contains("half");
            PaperSize paper = half ? PaperSize.A5 : PaperSize.A4;
            int pages = simple.render(paper, cashSaleContent(sale, companyProfile.get(), half), target, half);
            if (snapshot) {
                recordSimpleSnapshot(ReportTemplateKey.CASH_SALE, documentId, null, target, pages);
            }
            return target;
        }
        PdfDocumentRenderer.PrintRequest request = documentRequest(sale, ReportTemplateKey.CASH_SALE);
        return snapshot
                ? print(ReportTemplateKey.CASH_SALE, request, documentId, null, target)
                : renderDocumentOnly(request, target);
    }

    @Transactional
    public Path printReceipt(Integer paymentId, Path target) throws IOException {
        return renderReceipt(paymentId, target, true);
    }

    @Transactional
    public Path previewReceipt(Integer paymentId) throws IOException {
        return renderReceipt(paymentId, tempPdf(), false);
    }

    private Path renderReceipt(Integer paymentId, Path target, boolean snapshot) throws IOException {
        Payment payment = payments.load(paymentId);
        if (simpleLayout(ReportTemplateKey.PAYMENT_RECEIPT)) {
            int pages = simple.render(PaperSize.A5, receiptContent(payment, companyProfile.get()), target, true);
            if (snapshot) {
                recordSimpleSnapshot(ReportTemplateKey.PAYMENT_RECEIPT, null, paymentId, target, pages);
            }
            return target;
        }
        ReportTemplate template = effective(ReportTemplateKey.PAYMENT_RECEIPT);
        List<String> printed = templates.printedFields(template);

        List<PdfDocumentRenderer.MetaLine> meta = new ArrayList<>();
        for (String key : printed) {
            if (!LINE_FIELDS.contains(key)) {
                meta.add(new PdfDocumentRenderer.MetaLine(labelOf(ReportTemplateKey.PAYMENT_RECEIPT, key),
                        paymentValue(key, payment)));
            }
        }

        List<PdfDocumentRenderer.PrintColumn> columns = new ArrayList<>();
        for (String key : printed) {
            if (LINE_FIELDS.contains(key)) {
                columns.add(new PdfDocumentRenderer.PrintColumn(
                        labelOf(ReportTemplateKey.PAYMENT_RECEIPT, key),
                        ReportField.find(ReportTemplateKey.PAYMENT_RECEIPT, key).widthMm()));
            }
        }

        List<List<String>> rows = new ArrayList<>();
        for (PaymentKnockoff knockoff : payments.knockoffsOf(paymentId)) {
            List<String> row = new ArrayList<>();
            for (String key : printed) {
                if (LINE_FIELDS.contains(key)) {
                    row.add(knockoffValue(key, knockoff));
                }
            }
            rows.add(row);
        }

        PdfDocumentRenderer.PrintRequest request = new PdfDocumentRenderer.PrintRequest(
                template.getPaperSize(),
                "Payment receipt " + payment.getDocumentNumber(),
                template.getHeaderText(),
                template.getFooterText(),
                companyProfile.get(),
                meta,
                columns,
                rows,
                List.of(new PdfDocumentRenderer.MetaLine("Amount paid", Formats.amount(payment.getAmount()))));

        return snapshot
                ? print(ReportTemplateKey.PAYMENT_RECEIPT, request, null, paymentId, target)
                : renderDocumentOnly(request, target);
    }

    /** The Sales History report: one table, every printed field is a column. */
    @Transactional
    public Path printHistory(List<SalesHistoryRow> rows, Path target) throws IOException {
        return print(ReportTemplateKey.SALES_HISTORY, historyRequest(rows), null, null, target);
    }

    @Transactional
    public Path previewHistory(List<SalesHistoryRow> rows) throws IOException {
        return renderOnly(historyRequest(rows), tempPdf());
    }

    private PdfDocumentRenderer.PrintRequest historyRequest(List<SalesHistoryRow> rows) {
        ReportTemplate template = effective(ReportTemplateKey.SALES_HISTORY);
        List<String> printed = templates.printedFields(template);

        List<PdfDocumentRenderer.PrintColumn> columns = new ArrayList<>();
        for (String key : printed) {
            columns.add(new PdfDocumentRenderer.PrintColumn(
                    labelOf(ReportTemplateKey.SALES_HISTORY, key),
                    ReportField.find(ReportTemplateKey.SALES_HISTORY, key).widthMm()));
        }

        // Grouping orders by that field first; sorting then orders within each group.
        List<SalesHistoryRow> ordered = orderRows(rows, templates.orderOf(template));

        List<List<String>> body = new ArrayList<>();
        for (SalesHistoryRow row : ordered) {
            List<String> cells = new ArrayList<>();
            for (String key : printed) {
                cells.add(historyValue(key, row));
            }
            body.add(cells);
        }

        PdfDocumentRenderer.PrintRequest request = new PdfDocumentRenderer.PrintRequest(
                template.getPaperSize(),
                "Sales history",
                template.getHeaderText(),
                template.getFooterText(),
                companyProfile.get(),
                List.of(new PdfDocumentRenderer.MetaLine("Records", Integer.toString(rows.size()))),
                columns,
                body,
                List.of(new PdfDocumentRenderer.MetaLine("Total",
                        Formats.money(rows.stream()
                                .map(SalesHistoryRow::total)
                                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)))));
        return request;
    }

    // ------------------------------------------------------------------ building

    private PdfDocumentRenderer.PrintRequest documentRequest(SalesDocument document, ReportTemplateKey key) {
        ReportTemplate template = effective(key);
        List<String> printed = templates.printedFields(template);

        List<PdfDocumentRenderer.MetaLine> meta = new ArrayList<>();
        for (String fieldKey : printed) {
            if (!LINE_FIELDS.contains(fieldKey)) {
                meta.add(new PdfDocumentRenderer.MetaLine(labelOf(key, fieldKey),
                        documentValue(fieldKey, document)));
            }
        }

        List<PdfDocumentRenderer.PrintColumn> columns = new ArrayList<>();
        for (String fieldKey : printed) {
            if (LINE_FIELDS.contains(fieldKey)) {
                columns.add(new PdfDocumentRenderer.PrintColumn(labelOf(key, fieldKey),
                        ReportField.find(key, fieldKey).widthMm()));
            }
        }

        List<List<String>> rows = new ArrayList<>();
        for (DocumentLineItem item : document.getItems()) {
            List<String> row = new ArrayList<>();
            for (String fieldKey : printed) {
                if (LINE_FIELDS.contains(fieldKey)) {
                    row.add(lineValue(fieldKey, item));
                }
            }
            rows.add(row);
        }

        return new PdfDocumentRenderer.PrintRequest(
                template.getPaperSize(),
                key.label() + " " + document.getDocumentNumber(),
                template.getHeaderText(),
                template.getFooterText(),
                companyProfile.get(),
                meta,
                columns,
                rows,
                List.of(new PdfDocumentRenderer.MetaLine("Total", Formats.money(document.getTotalAmount()))));
    }

    /**
     * The format chosen for the current print, as an id rather than an entity: a loaded template
     * is detached, and its columns are lazy, so it must be re-read inside the transaction that
     * renders the document.
     */
    private final ThreadLocal<Integer> chosenFormatId = new ThreadLocal<>();

    private ReportTemplate effective(ReportTemplateKey key) {
        Integer chosen = chosenFormatId.get();
        if (chosen != null) {
            return templates.load(chosen);
        }
        Integer userId = session.current().map(user -> user.userId()).orElse(null);
        return templates.effective(key, userId);
    }

    private String labelOf(ReportTemplateKey key, String fieldKey) {
        return ReportField.find(key, fieldKey).label();
    }

    private String documentValue(String fieldKey, SalesDocument document) {
        return switch (fieldKey) {
            case "documentNumber" -> document.getDocumentNumber();
            case "date" -> Formats.date(document.getDocumentDate());
            case "customer" -> document.displayCustomerName();
            case "attention" -> nullToEmpty(document.displayCustomerAttention());
            case "ref1" -> document instanceof Quotation quotation ? nullToEmpty(quotation.getRef1()) : "";
            case "ref2" -> document instanceof Quotation quotation ? nullToEmpty(quotation.getRef2()) : "";
            case "validUntil" -> document instanceof Quotation quotation && quotation.getValidUntil() != null
                    ? Formats.date(quotation.getValidUntil()) : "";
            case "total" -> Formats.money(document.getTotalAmount());
            case "outstanding" -> document instanceof CashSale sale
                    ? Formats.money(sale.getOutstandingAmount()) : "";
            case "status" -> document.getStatus().label();
            default -> "";
        };
    }

    private String lineValue(String fieldKey, DocumentLineItem item) {
        return switch (fieldKey) {
            case "description" -> item.getDescription();
            case "uom" -> item.getUom();
            case "quantity" -> Formats.quantity(item.getQuantity());
            case "unitPrice" -> Formats.money(item.getUnitPrice());
            case "totalPrice" -> Formats.money(item.getTotalPrice());
            default -> "";
        };
    }

    private String paymentValue(String fieldKey, Payment payment) {
        return switch (fieldKey) {
            case "documentNumber" -> payment.getDocumentNumber();
            case "date" -> Formats.date(payment.getPaymentDate());
            case "customer" -> payment.getCustomer().getCustomerName();
            case "paymentType" -> payment.getPaymentType().getTypeName();
            case "description" -> payment.getDescription();
            case "amount" -> Formats.amount(payment.getAmount());
            default -> "";
        };
    }

    private String knockoffValue(String fieldKey, PaymentKnockoff knockoff) {
        return switch (fieldKey) {
            case "billNumber" -> "#" + knockoff.getCashSaleId();
            case "knockedOff" -> Formats.amount(knockoff.getKnockedOffAmount());
            case "remaining" -> Formats.money(knockoff.getRemainingBalance());
            default -> "";
        };
    }

    private String historyValue(String fieldKey, SalesHistoryRow row) {
        return switch (fieldKey) {
            case "documentNumber" -> row.documentNumber();
            case "date" -> Formats.date(row.date());
            case "customer" -> row.customer();
            case "ref1" -> row.ref1();
            case "ref2" -> row.ref2();
            case "type" -> row.type();
            case "description" -> row.description();
            case "total" -> Formats.money(row.total());
            case "status" -> row.status();
            default -> "";
        };
    }

    // ------------------------------------------------------------------ persistence

    /** Renders without recording a print snapshot, for preview. */
    private Path renderOnly(PdfDocumentRenderer.PrintRequest request, Path target) throws IOException {
        renderer.render(request, target);
        return target;
    }

    private Path renderDocumentOnly(PdfDocumentRenderer.PrintRequest request, Path target) throws IOException {
        renderer.render(request, target, true);
        return target;
    }

    private Path tempPdf() throws IOException {
        return java.nio.file.Files.createTempFile("cubs-preview-", ".pdf");
    }
    private Path print(ReportTemplateKey key, PdfDocumentRenderer.PrintRequest request,
                       Integer documentId, Integer paymentId, Path target) throws IOException {
        int pages = renderer.render(request, target, key == ReportTemplateKey.QUOTATION
                || key == ReportTemplateKey.CASH_SALE || key == ReportTemplateKey.PAYMENT_RECEIPT);
        recordSnapshot(key, request, documentId, paymentId, target, pages);
        return target;
    }

    private void recordSnapshot(ReportTemplateKey key, PdfDocumentRenderer.PrintRequest request,
                                Integer documentId, Integer paymentId, Path target, int pages) {
        ReportTemplate template = effective(key);

        DocumentPrintSnapshot snapshot = new DocumentPrintSnapshot();
        snapshot.setDocType(key.name());
        snapshot.setDocumentId(documentId);
        snapshot.setPaymentId(paymentId);
        snapshot.setTemplateId(template.getTemplateId());
        snapshot.setTemplateVersion(template.getUpdatedAt() == null ? 0 : template.getUpdatedAt().hashCode());
        snapshot.setPaperSize(request.paper().name());
        snapshot.setLayoutSnapshot(describe(request));
        snapshot.setRenderRef(target.getFileName() == null ? "" : target.getFileName().toString());
        snapshot.setSnapshotHash(hash(describe(request)));
        snapshot.setPrintedBy(session.require().userId());
        snapshot.setPrintedAt(LocalDateTime.now(clock));
        snapshots.save(snapshot);
    }

    /** A compact, human-readable record of the layout used, stored with the print. */
    private String describe(PdfDocumentRenderer.PrintRequest request) {
        StringBuilder text = new StringBuilder();
        text.append("paper=").append(request.paper())
                .append("; title=").append(request.title())
                .append("; header=").append(nullToEmpty(request.headerText()))
                .append("; footer=").append(nullToEmpty(request.footerText()))
                .append("; meta=");
        request.meta().forEach(line -> text.append(line.label()).append(','));
        text.append("; columns=");
        request.columns().forEach(column -> text.append(column.label()).append('/'));
        return text.toString();
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            return Integer.toHexString(value.hashCode());
        }
    }

    /** Applies the layout's grouping and sorting. Grouping wins, sorting decides within it. */
    private List<SalesHistoryRow> orderRows(List<SalesHistoryRow> rows,
                                            ReportTemplateService.Order order) {
        List<SalesHistoryRow> ordered = new ArrayList<>(rows);

        java.util.Comparator<SalesHistoryRow> sort = comparatorFor(order.sortField());
        if (sort != null) {
            ordered.sort(order.sortAscending() ? sort : sort.reversed());
        }

        java.util.Comparator<SalesHistoryRow> group = comparatorFor(order.groupField());
        if (group != null) {
            // List.sort is stable, so the order chosen above survives inside each group.
            ordered.sort(group);
        }
        return ordered;
    }

    private java.util.Comparator<SalesHistoryRow> comparatorFor(String fieldKey) {
        if (fieldKey == null) {
            return null;
        }
        java.util.Comparator<String> text = java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);
        java.util.Comparator<java.time.LocalDate> date =
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder());
        java.util.Comparator<java.math.BigDecimal> amount =
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder());

        return switch (fieldKey) {
            case "documentNumber" -> java.util.Comparator.comparing(SalesHistoryRow::documentNumber, text);
            case "date" -> java.util.Comparator.comparing(SalesHistoryRow::date, date);
            case "customer" -> java.util.Comparator.comparing(SalesHistoryRow::customer, text);
            case "ref1" -> java.util.Comparator.comparing(SalesHistoryRow::ref1, text);
            case "ref2" -> java.util.Comparator.comparing(SalesHistoryRow::ref2, text);
            case "type" -> java.util.Comparator.comparing(SalesHistoryRow::type, text);
            case "description" -> java.util.Comparator.comparing(SalesHistoryRow::description, text);
            case "total" -> java.util.Comparator.comparing(SalesHistoryRow::total, amount);
            case "status" -> java.util.Comparator.comparing(SalesHistoryRow::status, text);
            default -> null;
        };
    }
    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** The audit trail as a PDF. Not a CUBS_14 type, so it prints with a fixed A4 layout. */
    @Transactional
    public Path printAuditTrail(List<com.cubs.iam.audit.AuditTrail> rows, Path target) throws IOException {
        return renderer.render(auditRequest(rows), target) >= 0 ? target : target;
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Path previewAuditTrail(List<com.cubs.iam.audit.AuditTrail> rows) throws IOException {
        return renderOnly(auditRequest(rows), tempPdf());
    }

    private PdfDocumentRenderer.PrintRequest auditRequest(List<com.cubs.iam.audit.AuditTrail> rows) {
        List<PdfDocumentRenderer.PrintColumn> columns = List.of(
                new PdfDocumentRenderer.PrintColumn("Date and time", 32),
                new PdfDocumentRenderer.PrintColumn("User", 26),
                new PdfDocumentRenderer.PrintColumn("Role", 22),
                new PdfDocumentRenderer.PrintColumn("Module", 30),
                new PdfDocumentRenderer.PrintColumn("Action", 40),
                new PdfDocumentRenderer.PrintColumn("Document no.", 30),
                new PdfDocumentRenderer.PrintColumn("Description", 62));

        List<List<String>> body = new ArrayList<>();
        for (com.cubs.iam.audit.AuditTrail row : rows) {
            body.add(List.of(
                    Formats.dateTime(row.getActionTimestamp()),
                    nullToEmpty(row.getActorUsername()),
                    com.cubs.iam.audit.AuditLabels.role(row.getRoleCode()),
                    com.cubs.iam.audit.AuditLabels.module(row.getModuleCode()),
                    com.cubs.iam.audit.AuditLabels.action(row.getActionType()),
                    nullToEmpty(row.getDocumentNumber()),
                    nullToEmpty(row.getDescription())));
        }

        PdfDocumentRenderer.PrintRequest request = new PdfDocumentRenderer.PrintRequest(
                PaperSize.A4, "Audit trail", "Audit Trail", "Read-only. Retained for 12 months.",
                companyProfile.get(),
                List.of(new PdfDocumentRenderer.MetaLine("Records", Integer.toString(rows.size()))),
                columns, body, List.of());

        return request;
    }

    /**
     * CUBS_14 A-1: renders the layout in force against the most recent record of that type.
     *
     * <p>No snapshot is recorded — a preview is a look, not a print.</p>
     */
    @Transactional(readOnly = true)
    public Path preview(ReportTemplateKey key, Path target) throws IOException {
        PdfDocumentRenderer.PrintRequest request = switch (key) {
            case QUOTATION -> documentRequest(
                    quotations.search(null, null, false).stream().findFirst()
                            .orElseThrow(() -> new IllegalStateException("No quotation to preview.")), key);
            case CASH_SALE -> documentRequest(
                    cashSales.search(null, null, false).stream().findFirst()
                            .orElseThrow(() -> new IllegalStateException("No cash sale to preview.")), key);
            case PAYMENT_RECEIPT -> { throw new IllegalStateException("Use the payment screen to preview a receipt."); }
            case SALES_HISTORY -> historyRequest(
                    history.search(com.cubs.reporting.history.SalesHistoryFilter.none()));
        };
        renderer.render(request, target, key == ReportTemplateKey.QUOTATION || key == ReportTemplateKey.CASH_SALE);
        return target;
    }
    /** Exposed for the CUBS_14 preview, which renders the layout without recording a print. */
    public PdfDocumentRenderer.PrintRequest previewRequest(SalesDocument document, ReportTemplateKey key) {
        return documentRequest(document, key);
    }

    /** Paper size of the layout currently in force, for the preview label. */
    public PaperSize paperSizeOf(ReportTemplateKey key) {
        return effective(key).getPaperSize();
    }
}
