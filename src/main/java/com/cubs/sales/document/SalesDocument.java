package com.cubs.sales.document;

import com.cubs.masterdata.customer.Customer;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The shared half of a quotation and a cash sale ({@code sales_document}).
 *
 * <p>Both document kinds live in this table with their own extension table, so the common columns
 * (number, date, customer, amounts, status) are defined once. {@code doc_type} is the JPA
 * discriminator.</p>
 */
@Entity
@Table(name = "sales_document")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "doc_type", discriminatorType = DiscriminatorType.STRING, length = 20)
public abstract class SalesDocument {

    /** CUBS_03/04 constraint: a document holds at least one and at most two hundred items. */
    public static final int MAX_ITEMS = 200;

    /** CUBS_03/04 constraint: a quantity is a whole number up to 999,999. */
    public static final int MAX_QUANTITY = 999_999;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "document_id")
    private Integer documentId;

    /** Registered in {@code document_number_registry}; unique across every document type. */
    @Column(name = "document_number", nullable = false, length = 50)
    private String documentNumber;

    @Column(name = "document_date", nullable = false)
    private LocalDate documentDate;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    /**
     * The customer as they stood when this document was saved. CUBS_03 step 3 allows the name
     * to be changed on the form, and a later rename of the customer must not rewrite the
     * printout of a document that has already been issued.
     */
    @Column(name = "customer_name", length = 100)
    private String customerName;

    @Column(name = "customer_address", length = 250)
    private String customerAddress;

    @Column(name = "customer_attention", length = 100)
    private String customerAttention;

    @Column(name = "created_by", nullable = false)
    private Integer createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "subtotal", nullable = false)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SalesDocumentStatus status;

    /** Free text printed under the lines. Per document: terms differ from one bill to the next. */
    @Column(name = "payment_terms", length = 100)
    private String paymentTerms;

    @Column(name = "delivery_terms", length = 100)
    private String deliveryTerms;

    @Column(name = "validity_text", length = 150)
    private String validityText;

    @Column(name = "notes_text", length = 500)
    private String notesText;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "is_archived", nullable = false)
    private boolean archived;

    @Column(name = "archived_by")
    private Integer archivedBy;

    @Column(name = "archived_at")
    private LocalDateTime archivedAt;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<DocumentLineItem> items = new ArrayList<>();

    /** Adds a line and keeps both sides of the association consistent. */
    public void addItem(DocumentLineItem item) {
        item.setDocument(this);
        item.setLineNo(items.size() + 1);
        items.add(item);
    }

    /** Takes a copy of the customer details as they are now. Called on every save. */
    public void snapshotCustomer() {
        if (customer != null) {
            this.customerName = customer.getCustomerName();
            this.customerAddress = customer.getAddress();
            this.customerAttention = customer.getAttention();
        }
    }

    /** The name to print: the snapshot when there is one, otherwise the linked customer. */
    public String displayCustomerName() {
        return customerName != null ? customerName : (customer != null ? customer.getCustomerName() : "");
    }

    public String displayCustomerAddress() {
        return customerAddress != null ? customerAddress : (customer != null ? customer.getAddress() : null);
    }

    public String displayCustomerAttention() {
        return customerAttention != null ? customerAttention : (customer != null ? customer.getAttention() : null);
    }

    /**
     * Replaces the snapped name with what the user typed on the form (CUBS_03 step 3: "the
     * customer name may still be changed on the form"). A blank keeps the customer's own name.
     */
    public void applyCustomerNameOverride(String name) {
        if (name != null && !name.isBlank()) {
            this.customerName = name.trim();
        }
    }

    public void applyCustomerSnapshot(String name, String address, String attention) {
        this.customerName = name;
        this.customerAddress = address;
        this.customerAttention = attention;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerAddress() {
        return customerAddress;
    }

    public String getCustomerAttention() {
        return customerAttention;
    }

    /** Recomputes subtotal and total from the line items (CUBS_03/04 rule). */
    public void recalculateTotals() {
        BigDecimal sum = items.stream()
                .map(DocumentLineItem::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.subtotal = sum.setScale(2, java.math.RoundingMode.HALF_UP);
        // The specification never mentions tax; the column is kept at zero rather than removed.
        this.taxAmount = BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
        this.totalAmount = this.subtotal.add(this.taxAmount);
    }

    public Integer getDocumentId() {
        return documentId;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public void setDocumentNumber(String documentNumber) {
        this.documentNumber = documentNumber;
    }

    public LocalDate getDocumentDate() {
        return documentDate;
    }

    public void setDocumentDate(LocalDate documentDate) {
        this.documentDate = documentDate;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public Integer getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Integer createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public SalesDocumentStatus getStatus() {
        return status;
    }

    public void setStatus(SalesDocumentStatus status) {
        this.status = status;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public Integer getArchivedBy() {
        return archivedBy;
    }

    public void setArchivedBy(Integer archivedBy) {
        this.archivedBy = archivedBy;
    }

    public LocalDateTime getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(LocalDateTime archivedAt) {
        this.archivedAt = archivedAt;
    }

    public List<DocumentLineItem> getItems() {
        return items;
    }

    public void clearItems() {
        items.clear();
    }
    public String getPaymentTerms() {
        return paymentTerms;
    }

    public void setPaymentTerms(String paymentTerms) {
        this.paymentTerms = paymentTerms;
    }

    public String getDeliveryTerms() {
        return deliveryTerms;
    }

    public void setDeliveryTerms(String deliveryTerms) {
        this.deliveryTerms = deliveryTerms;
    }

    public String getValidityText() {
        return validityText;
    }

    public void setValidityText(String validityText) {
        this.validityText = validityText;
    }

    public String getNotesText() {
        return notesText;
    }

    public void setNotesText(String notesText) {
        this.notesText = notesText;
    }
}
