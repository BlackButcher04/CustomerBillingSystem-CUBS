package com.cubs.sales.transfer;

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

/** One line of a transfer: how much of a quotation line went to cash sales (CUBS_13). */
@Entity
@Table(name = "quotation_transfer_item")
public class QuotationTransferItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "transfer_item_id")
    private Integer transferItemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false)
    private QuotationTransfer transfer;

    @Column(name = "quotation_line_item_id", nullable = false)
    private Integer quotationLineItemId;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    public Integer getTransferItemId() {
        return transferItemId;
    }

    public QuotationTransfer getTransfer() {
        return transfer;
    }

    public void setTransfer(QuotationTransfer transfer) {
        this.transfer = transfer;
    }

    public Integer getQuotationLineItemId() {
        return quotationLineItemId;
    }

    public void setQuotationLineItemId(Integer quotationLineItemId) {
        this.quotationLineItemId = quotationLineItemId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
}
