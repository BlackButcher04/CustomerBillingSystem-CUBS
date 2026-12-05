package com.cubs.sales.cashsale;

import com.cubs.sales.document.SalesDocument;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** CUBS_04: a cash sale tracks what is still owed and, when transferred, where it came from. */
@Entity
@Table(name = "cash_sale")
@DiscriminatorValue("CASH_SALE")
@PrimaryKeyJoinColumn(name = "document_id")
public class CashSale extends SalesDocument {

    /** Set when CUBS_13 created this bill from a quotation. */
    @Column(name = "source_quotation_id")
    private Integer sourceQuotationId;

    @Column(name = "outstanding_amount", nullable = false)
    private BigDecimal outstandingAmount = BigDecimal.ZERO;

    public Integer getSourceQuotationId() {
        return sourceQuotationId;
    }

    public void setSourceQuotationId(Integer sourceQuotationId) {
        this.sourceQuotationId = sourceQuotationId;
    }

    public BigDecimal getOutstandingAmount() {
        return outstandingAmount;
    }

    public void setOutstandingAmount(BigDecimal outstandingAmount) {
        this.outstandingAmount = outstandingAmount;
    }
}
