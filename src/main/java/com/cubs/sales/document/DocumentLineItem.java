package com.cubs.sales.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * One line of a quotation or cash sale ({@code document_line_item}).
 *
 * <p>{@code transferredQty} and {@code remainingQty} are what make partial transfer work: a
 * quotation line can be handed to cash sales in several goes, and the remaining quantity is the
 * only quantity a later transfer may use (CUBS_13).</p>
 */
@Entity
@Table(name = "document_line_item")
public class DocumentLineItem {

    @jakarta.persistence.Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    @Column(name = "line_item_id")
    private Integer lineItemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private SalesDocument document;

    @Column(name = "line_no", nullable = false)
    private Integer lineNo;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    @Column(name = "uom", nullable = false, length = 20)
    private String uom;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "total_price", nullable = false)
    private BigDecimal totalPrice;

    @Column(name = "transferred_qty", nullable = false)
    private Integer transferredQty = 0;

    @Column(name = "remaining_qty", nullable = false)
    private Integer remainingQty;

    /** CUBS_03 rule: the total price of an item is the quantity multiplied by the unit price. */
    public void recalculateTotal() {
        this.totalPrice = unitPrice
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public Integer getLineItemId() {
        return lineItemId;
    }

    public SalesDocument getDocument() {
        return document;
    }

    public void setDocument(SalesDocument document) {
        this.document = document;
    }

    public Integer getLineNo() {
        return lineNo;
    }

    public void setLineNo(Integer lineNo) {
        this.lineNo = lineNo;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getUom() {
        return uom;
    }

    public void setUom(String uom) {
        this.uom = uom;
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

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }

    public Integer getTransferredQty() {
        return transferredQty;
    }

    public void setTransferredQty(Integer transferredQty) {
        this.transferredQty = transferredQty;
    }

    public Integer getRemainingQty() {
        return remainingQty;
    }

    public void setRemainingQty(Integer remainingQty) {
        this.remainingQty = remainingQty;
    }
}
