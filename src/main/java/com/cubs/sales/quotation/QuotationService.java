package com.cubs.sales.quotation;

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
 * Quotations — use case CUBS_03.
 *
 * <p>A quotation may be edited or deleted only while its status is still QUOTATION and nothing has
 * been transferred. Deleting is a soft delete: CUBS_03 A-3 keeps the document number and its
 * details "in the audit trail", so the row stays and only leaves the active list.</p>
 */
@Service
public class QuotationService {

    public record Form(Integer customerId, String ref1, String ref2, LocalDate validUntil,
                       String documentNumber, LocalDate documentDate, String customerName,
                       String paymentTerms, String deliveryTerms, String validityText, String notesText) {

        /** The shape used where no printed terms are captured. */
        public Form(Integer customerId, String ref1, String ref2, LocalDate validUntil,
                    String documentNumber, LocalDate documentDate, String customerName) {
            this(customerId, ref1, ref2, validUntil, documentNumber, documentDate, customerName,
                    null, null, null, null);
        }

        /** The shape used where the customer name is not overridden. */
        public Form(Integer customerId, String ref1, String ref2, LocalDate validUntil,
                    String documentNumber, LocalDate documentDate) {
            this(customerId, ref1, ref2, validUntil, documentNumber, documentDate, null,
                    null, null, null, null);
        }
    }

    private final QuotationRepository quotations;
    private final CustomerRepository customers;
    private final NumberGenerator numbers;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public QuotationService(QuotationRepository quotations, CustomerRepository customers,
                            NumberGenerator numbers, AuditService audit,
                            SessionContext session, Clock clock) {
        this.quotations = quotations;
        this.customers = customers;
        this.numbers = numbers;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Quotation> search(String text, SalesDocumentStatus status, boolean includeDeleted) {
        Specification<Quotation> filter = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("customer").get("customerName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("ref1"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("ref2"), "")), pattern)));
            }
            return conditions.isEmpty() ? cb.conjunction() : cb.and(conditions.toArray(Predicate[]::new));
        };
        return quotations.findAll(filter,
                Sort.by(Sort.Direction.DESC, "documentDate").and(Sort.by(Sort.Direction.DESC, "documentId")));
    }

    /** Quotations that still have a remaining quantity, for the transfer picker. */
    @Transactional(readOnly = true)
    public List<Quotation> open() {
        return quotations.findByStatusInAndDeletedFalseOrderByDocumentDateAsc(
                List.of(SalesDocumentStatus.QUOTATION, SalesDocumentStatus.PARTIALLY_TRANSFERRED));
    }

    @Transactional(readOnly = true)
    public Quotation load(Integer documentId) {
        Quotation quotation = quotations.findById(documentId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The quotation no longer exists."));

        // The lines are a lazy collection. A desktop screen reads them after this method
        // returns, with no session open, so they must be loaded here or the form shows none.
        quotation.getItems().size();
        return quotation;
    }

    @Transactional
    public Quotation create(Form form, List<ItemInput> items) {
        Customer customer = requireCustomer(form);
        DocumentValidation.validateItems(items);

        LocalDate date = form.documentDate() == null ? LocalDate.now(clock) : form.documentDate();
        String number = numbers.reserve(DocumentType.QUOTATION, form.documentNumber());

        Quotation quotation = new Quotation();
        quotation.setDocumentNumber(number);
        quotation.setDocumentDate(date);
        quotation.setCustomer(customer);
        quotation.setRef1(trimToNull(form.ref1()));
        quotation.setRef2(trimToNull(form.ref2()));
        quotation.setValidUntil(form.validUntil());
        quotation.setStatus(SalesDocumentStatus.QUOTATION);
        quotation.setCreatedBy(session.require().userId());
        quotation.setCreatedAt(LocalDateTime.now(clock));
        quotation.snapshotCustomer();
        quotation.applyCustomerNameOverride(form.customerName());
        quotation.setPaymentTerms(trimToNull(form.paymentTerms()));
        quotation.setDeliveryTerms(trimToNull(form.deliveryTerms()));
        quotation.setValidityText(trimToNull(form.validityText()));
        quotation.setNotesText(trimToNull(form.notesText()));
        DocumentValidation.applyItems(quotation, items);
        quotations.save(quotation);

        audit.record(AuditEvent.of(ModuleCode.QUOTATION, AuditAction.DOCUMENT_CREATED)
                .description("Created quotation " + number + " for " + customer.getCustomerName())
                .document(DocumentType.QUOTATION.name(), quotation.getDocumentId(), number)
                .newValues("total=" + quotation.getTotalAmount() + ", items=" + quotation.getItems().size()));

        return quotation;
    }

    @Transactional
    public Quotation update(Integer documentId, Form form, List<ItemInput> items) {
        Quotation quotation = load(documentId);
        requireEditable(quotation);
        Customer customer = requireCustomer(form);
        DocumentValidation.validateItems(items);

        String before = "customer=" + quotation.getCustomer().getCustomerName()
                + ", total=" + quotation.getTotalAmount()
                + ", items=" + quotation.getItems().size();

        quotation.setCustomer(customer);
        quotation.setRef1(trimToNull(form.ref1()));
        quotation.setRef2(trimToNull(form.ref2()));
        quotation.setValidUntil(form.validUntil());
        if (form.documentDate() != null) {
            quotation.setDocumentDate(form.documentDate());
        }
        quotation.setUpdatedAt(LocalDateTime.now(clock));

        // Delete the old lines and flush before inserting the new ones: document_line_item has a
        // unique (document_id, line_no), so an insert that reuses line 1 must not be issued while
        // the previous line 1 is still pending deletion in the same flush.
        quotation.clearItems();
        quotations.saveAndFlush(quotation);

        quotation.snapshotCustomer();
        quotation.applyCustomerNameOverride(form.customerName());
        quotation.setPaymentTerms(trimToNull(form.paymentTerms()));
        quotation.setDeliveryTerms(trimToNull(form.deliveryTerms()));
        quotation.setValidityText(trimToNull(form.validityText()));
        quotation.setNotesText(trimToNull(form.notesText()));
        DocumentValidation.applyItems(quotation, items);
        quotations.save(quotation);

        audit.record(AuditEvent.of(ModuleCode.QUOTATION, AuditAction.DOCUMENT_UPDATED)
                .description("Updated quotation " + quotation.getDocumentNumber())
                .document(DocumentType.QUOTATION.name(), documentId, quotation.getDocumentNumber())
                .oldValues(before)
                .newValues("customer=" + customer.getCustomerName()
                        + ", total=" + quotation.getTotalAmount()
                        + ", items=" + quotation.getItems().size()));

        return quotation;
    }

    /** A-3: only a quotation that was never transferred may be deleted. */
    @Transactional
    public void delete(Integer documentId) {
        Quotation quotation = load(documentId);
        requireEditable(quotation);

        quotation.setDeleted(true);
        quotation.setUpdatedAt(LocalDateTime.now(clock));
        quotations.save(quotation);

        audit.record(AuditEvent.of(ModuleCode.QUOTATION, AuditAction.DOCUMENT_DELETED)
                .description("Deleted quotation " + quotation.getDocumentNumber())
                .document(DocumentType.QUOTATION.name(), documentId, quotation.getDocumentNumber())
                .oldValues("is_deleted=false")
                .newValues("is_deleted=true"));
    }

    /** CUBS_03 rule: editable only while the status is Quotation and nothing was transferred. */
    private void requireEditable(Quotation quotation) {
        boolean transferred = quotation.getItems().stream()
                .anyMatch(item -> item.getTransferredQty() != null && item.getTransferredQty() > 0);

        if (!quotation.getStatus().allowsQuotationEdit() || transferred) {
            throw new CubsException(ErrorCode.UNEXPECTED,
                    "A quotation may be edited or deleted only while it has not been transferred to cash sales.");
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

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
