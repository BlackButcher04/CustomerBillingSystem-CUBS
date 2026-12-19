package com.cubs.sales.payment;

import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.paymenttype.PaymentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A knockoff payment ({@code payment}) — CUBS_05.
 *
 * <p>{@code unappliedAmount} is always zero: the specification's E-3 forbids paying more than the
 * selected bills owe, so there is never a surplus to carry.</p>
 */
@Entity
@Table(name = "payment")
public class Payment {

    /** Status label for a bounced cheque payment, shared by the Payments and Sales History lists. */
    public static final String STATUS_BOUNCED = "Bounced";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Integer paymentId;

    @Column(name = "document_number", nullable = false, length = 50)
    private String documentNumber;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    /** CUBS_05 rule: filled in automatically with "Payments" but remains changeable. */
    @Column(name = "description", nullable = false, length = 200)
    private String description = "Payments";

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "payment_type_id", nullable = false)
    private PaymentType paymentType;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "unapplied_amount", nullable = false)
    private BigDecimal unappliedAmount = BigDecimal.ZERO;

    @Column(name = "is_finalized", nullable = false)
    private boolean finalized;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "is_archived", nullable = false)
    private boolean archived;

    @Column(name = "archived_by")
    private Integer archivedBy;

    @Column(name = "archived_at")
    private LocalDateTime archivedAt;

    @Column(name = "remarks", length = 500)
    private String remarks;

    /**
     * The cheque the bill was paid with. The ERD has no place for it; see
     * {@code docs/schema/deviations.md} under V16. Null for cash and card payments.
     */
    @Column(name = "cheque_number", length = 50)
    private String chequeNumber;

    /**
     * True when that cheque bounced. The knock-offs are reversed at that moment, so the bills go
     * back to owing; see {@code docs/schema/deviations.md} under V17.
     */
    @Column(name = "is_bounced", nullable = false)
    private boolean bounced;

    @Column(name = "bounced_on")
    private LocalDate bouncedOn;

    @Column(name = "created_by", nullable = false)
    private Integer createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Integer getPaymentId() {
        return paymentId;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public void setDocumentNumber(String documentNumber) {
        this.documentNumber = documentNumber;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public void setPaymentType(PaymentType paymentType) {
        this.paymentType = paymentType;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(LocalDate paymentDate) {
        this.paymentDate = paymentDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getUnappliedAmount() {
        return unappliedAmount;
    }

    public void setUnappliedAmount(BigDecimal unappliedAmount) {
        this.unappliedAmount = unappliedAmount;
    }

    public boolean isFinalized() {
        return finalized;
    }

    public void setFinalized(boolean finalized) {
        this.finalized = finalized;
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

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public String getChequeNumber() {
        return chequeNumber;
    }

    public void setChequeNumber(String chequeNumber) {
        this.chequeNumber = chequeNumber;
    }

    public boolean isBounced() {
        return bounced;
    }

    public void setBounced(boolean bounced) {
        this.bounced = bounced;
    }

    public LocalDate getBouncedOn() {
        return bouncedOn;
    }

    public void setBouncedOn(LocalDate bouncedOn) {
        this.bouncedOn = bouncedOn;
    }

    /**
     * The label the Payments list shows for this payment. A bounced cheque keeps its record and
     * reads {@code Bounced}; otherwise a finalised payment reads {@code Paid} and an unfinished one
     * reads {@code Draft}.
     */
    public String statusLabel() {
        if (bounced) {
            return STATUS_BOUNCED;
        }
        return finalized ? "Paid" : "Draft";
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
}
