package com.cubs.sales.cashsale;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.NumberGenerator;
import com.cubs.sales.document.DocumentValidation;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.SalesDocumentStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cash sales — use case CUBS_04.
 *
 * <p>A cash sale may be edited or deleted only while no payment has knocked any part of it off
 * (CUBS_04 rule), which in this model means its status is still CASH_SALES. Once a payment has
 * touched it the status becomes PARTIALLY_PAID or PAID and the document is read-only.</p>
 */
@Service
public class CashSaleService {

    public record Form(Integer customerId, String documentNumber, LocalDate documentDate,
                       String customerName, String ref1, String ref2, String paymentTerms,
                       String deliveryTerms, String validityText, String notesText) {

        public Form(Integer customerId, String documentNumber, LocalDate documentDate,
                    String customerName, String ref1, String ref2) {
            this(customerId, documentNumber, documentDate, customerName, ref1, ref2,
                    null, null, null, null);
        }

        /** The shape used where the references are not captured. */
        public Form(Integer customerId, String documentNumber, LocalDate documentDate,
                    String customerName) {
            this(customerId, documentNumber, documentDate, customerName, null, null,
                    null, null, null, null);
        }

        /** The shape used where the customer name is not overridden. */
        public Form(Integer customerId, String documentNumber, LocalDate documentDate) {
            this(customerId, documentNumber, documentDate, null, null, null,
                    null, null, null, null);
        }
    }

    private final CashSaleRepository cashSales;
    private final CustomerRepository customers;
    private final NumberGenerator numbers;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public CashSaleService(CashSaleRepository cashSales, CustomerRepository customers,
                           NumberGenerator numbers, AuditService audit,
                           SessionContext session, Clock clock) {
        this.cashSales = cashSales;
        this.customers = customers;
        this.numbers = numbers;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CashSale> search(String text, SalesDocumentStatus status, boolean includeDeleted) {
        Specification<CashSale> filter = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (!includeDeleted) {
                conditions.add(cb.isFalse(root.get("deleted")));
            }
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.trim().toLowerCase() + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(root.get("documentNumber")), pattern),
                        cb.like(cb.lower(root.get("customer").get("customerName")), pattern)));
            }
            return conditions.isEmpty() ? cb.conjunction() : cb.and(conditions.toArray(Predicate[]::new));
        };
        return cashSales.findAll(filter,
                Sort.by(Sort.Direction.DESC, "documentDate").and(Sort.by(Sort.Direction.DESC, "documentId")));
    }

    /** Bills that still owe money, oldest first — the order CUBS_05 allocates in. */
    @Transactional(readOnly = true)
    public List<CashSale> outstandingFor(Integer customerId) {
        return cashSales.findOutstandingForCustomer(customerId,
                List.of(SalesDocumentStatus.CASH_SALES, SalesDocumentStatus.PARTIALLY_PAID));
    }

    @Transactional(readOnly = true)
    public CashSale load(Integer documentId) {
        CashSale sale = cashSales.findById(documentId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The cash sale no longer exists."));

        // The lines are a lazy collection. A desktop screen reads them after this method
        // returns, with no session open, so they must be loaded here or the form shows none.
        sale.getItems().size();
        return sale;
    }

    @Transactional
    public CashSale create(Form form, List<ItemInput> items) {
        Customer customer = requireCustomer(form);
        DocumentValidation.validateItems(items);

        LocalDate date = form.documentDate() == null ? LocalDate.now(clock) : form.documentDate();
        String number = numbers.reserve(DocumentType.CASH_SALE, form.documentNumber());

        CashSale sale = new CashSale();
        sale.setDocumentNumber(number);
        sale.setDocumentDate(date);
        sale.setCustomer(customer);
        sale.setStatus(SalesDocumentStatus.CASH_SALES);
        sale.setCreatedBy(session.require().userId());
        sale.setCreatedAt(LocalDateTime.now(clock));
        sale.snapshotCustomer();
        sale.applyCustomerNameOverride(form.customerName());
        sale.setPaymentTerms(form.paymentTerms());
        sale.setDeliveryTerms(form.deliveryTerms());
        sale.setValidityText(form.validityText());
        sale.setNotesText(form.notesText());
        sale.setRef1(form.ref1());
        sale.setRef2(form.ref2());
        DocumentValidation.applyItems(sale, items);
        // Nothing has been paid yet, so the whole total is outstanding.
        sale.setOutstandingAmount(sale.getTotalAmount());
        cashSales.save(sale);

        audit.record(AuditEvent.of(ModuleCode.CASH_SALES, AuditAction.DOCUMENT_CREATED)
                .description("Created cash sale " + number + " for " + customer.getCustomerName())
                .document(DocumentType.CASH_SALE.name(), sale.getDocumentId(), number)
                .newValues("total=" + sale.getTotalAmount() + ", outstanding=" + sale.getOutstandingAmount()));

        return sale;
    }

    @Transactional
    public CashSale update(Integer documentId, Form form, List<ItemInput> items) {
        CashSale sale = load(documentId);
        requireEditable(sale);
        Customer customer = requireCustomer(form);
        DocumentValidation.validateItems(items);

        String before = "customer=" + sale.getCustomer().getCustomerName()
                + ", total=" + sale.getTotalAmount();

        sale.setCustomer(customer);
        if (form.documentDate() != null) {
            sale.setDocumentDate(form.documentDate());
        }
        sale.setUpdatedAt(LocalDateTime.now(clock));

        // See QuotationService.update: flush the deletions before inserting lines that reuse
        // the same (document_id, line_no) pairs.
        sale.clearItems();
        cashSales.saveAndFlush(sale);

        sale.snapshotCustomer();
        sale.applyCustomerNameOverride(form.customerName());
        sale.setPaymentTerms(form.paymentTerms());
        sale.setDeliveryTerms(form.deliveryTerms());
        sale.setValidityText(form.validityText());
        sale.setNotesText(form.notesText());
        sale.setRef1(form.ref1());
        sale.setRef2(form.ref2());
        DocumentValidation.applyItems(sale, items);
        sale.setOutstandingAmount(sale.getTotalAmount());
        cashSales.save(sale);

        audit.record(AuditEvent.of(ModuleCode.CASH_SALES, AuditAction.DOCUMENT_UPDATED)
                .description("Updated cash sale " + sale.getDocumentNumber())
                .document(DocumentType.CASH_SALE.name(), documentId, sale.getDocumentNumber())
                .oldValues(before)
                .newValues("customer=" + customer.getCustomerName()
                        + ", total=" + sale.getTotalAmount()));

        return sale;
    }

    @Transactional
    public void delete(Integer documentId) {
        CashSale sale = load(documentId);
        requireEditable(sale);

        sale.setDeleted(true);
        sale.setUpdatedAt(LocalDateTime.now(clock));
        cashSales.save(sale);

        audit.record(AuditEvent.of(ModuleCode.CASH_SALES, AuditAction.DOCUMENT_DELETED)
                .description("Deleted cash sale " + sale.getDocumentNumber())
                .document(DocumentType.CASH_SALE.name(), documentId, sale.getDocumentNumber())
                .oldValues("is_deleted=false")
                .newValues("is_deleted=true"));
    }

    /**
     * Cancels or restores a bill.
     *
     * <p>A bill that a payment knocked off cannot be cancelled: the knock-off would then point at
     * a document that is no longer owed. The payment must be deleted first, which returns the bill
     * to Cash sales.</p>
     *
     * <p>Cancelling is not deleting. The number was issued, so the document stays in the register
     * and in the audit trail; it simply stops being offered for payment.</p>
     */
    @Transactional
    public CashSale setCancelled(Integer documentId, boolean cancelled) {
        CashSale sale = load(documentId);

        if (cancelled) {
            if (sale.getStatus() == SalesDocumentStatus.PAID
                    || sale.getStatus() == SalesDocumentStatus.PARTIALLY_PAID) {
                throw new CubsException(ErrorCode.PAYMENT_IN_USE,
                        "A bill that a payment has knocked off cannot be cancelled. "
                                + "Delete the payment first, then cancel the bill.");
            }
            sale.setStatus(SalesDocumentStatus.CANCELLED);
        } else {
            if (sale.getStatus() != SalesDocumentStatus.CANCELLED) {
                return sale;
            }
            sale.setStatus(SalesDocumentStatus.CASH_SALES);
        }

        sale.setUpdatedAt(LocalDateTime.now(clock));
        cashSales.save(sale);

        audit.record(AuditEvent.of(ModuleCode.CASH_SALES, AuditAction.DOCUMENT_UPDATED)
                .description((cancelled ? "Cancelled cash sale " : "Restored cash sale ")
                        + sale.getDocumentNumber())
                .document(DocumentType.CASH_SALE.name(), documentId, sale.getDocumentNumber())
                .newValues("status=" + sale.getStatus()));

        return sale;
    }

    /** CUBS_04 rule: editable only while no payment has knocked it off. */
    private void requireEditable(CashSale sale) {
        if (!sale.getStatus().allowsCashSaleEdit()) {
            throw new CubsException(ErrorCode.PAYMENT_IN_USE,
                    "A cash sale that has been knocked off by a payment can only be viewed.");
        }
    }

    private Customer requireCustomer(Form form) {
        if (form.customerId() == null) {
            throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE);
        }
        return customers.findById(form.customerId())
                .orElseThrow(() -> new CubsException(ErrorCode.DOCUMENT_INCOMPLETE,
                        "The selected customer no longer exists."));
    }
}
