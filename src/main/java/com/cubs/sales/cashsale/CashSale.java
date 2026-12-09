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

    /** References typed on the bill itself. Not copied from a quotation: a bill has its own. */
    @Column(name = "ref_1", length = 100)
    private String ref1;

    @Column(name = "ref_2", length = 100)
    private String ref2;

    @Column(name = "outstanding_amount", nullable = false)
    private BigDecimal outstandingAmount = BigDecimal.ZERO;

    public String getRef1() {
        return ref1;
    }

    public void setRef1(String ref1) {
        this.ref1 = ref1;
    }

    public String getRef2() {
        return ref2;
    }

    public void setRef2(String ref2) {
        this.ref2 = ref2;
    }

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
