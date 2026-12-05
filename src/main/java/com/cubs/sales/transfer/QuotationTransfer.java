package com.cubs.sales.transfer;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A recorded transfer from a quotation to cash sales (CUBS_13).
 *
 * <p>The quotation is kept permanently: CUBS_13 rule "the transfer does not delete the quotation,
 * because the quotation is kept for the reference of the audit trail and of the sales history".</p>
 */
@Entity
@Table(name = "quotation_transfer")
public class QuotationTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "transfer_id")
    private Integer transferId;

    @Column(name = "quotation_id", nullable = false)
    private Integer quotationId;

    /** The bill this transfer produced, so both documents can name each other. */
    @Column(name = "cash_sale_id")
    private Integer cashSaleId;

    @Column(name = "transfer_date", nullable = false)
    private LocalDate transferDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_mode", nullable = false, length = 10)
    private TransferMode transferMode;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "created_by", nullable = false)
    private Integer createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("transferItemId ASC")
    private List<QuotationTransferItem> items = new ArrayList<>();

    public void addItem(QuotationTransferItem item) {
        item.setTransfer(this);
        items.add(item);
    }

    public Integer getTransferId() {
        return transferId;
    }

    public Integer getQuotationId() {
        return quotationId;
    }

    public void setQuotationId(Integer quotationId) {
        this.quotationId = quotationId;
    }

    public Integer getCashSaleId() {
        return cashSaleId;
    }

    public void setCashSaleId(Integer cashSaleId) {
        this.cashSaleId = cashSaleId;
    }

    public LocalDate getTransferDate() {
        return transferDate;
    }

    public void setTransferDate(LocalDate transferDate) {
        this.transferDate = transferDate;
    }

    public TransferMode getTransferMode() {
        return transferMode;
    }

    public void setTransferMode(TransferMode transferMode) {
        this.transferMode = transferMode;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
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

    public List<QuotationTransferItem> getItems() {
        return items;
    }
}
