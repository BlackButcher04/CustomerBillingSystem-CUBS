package com.cubs.sales.document;

/**
 * The document lifecycle (CUBS_03, CUBS_04, CUBS_13).
 *
 * <p>A quotation moves QUOTATION to PARTIALLY_TRANSFERRED to TRANSFERRED; a cash sale moves
 * CASH_SALES to PARTIALLY_PAID to PAID. The two families never mix, which is why every guard in
 * the services checks the family as well as the value.</p>
 */
public enum SalesDocumentStatus {

    QUOTATION("Quotation"),
    PARTIALLY_TRANSFERRED("Partially transferred"),
    TRANSFERRED("Transferred"),

    CASH_SALES("Cash sales"),
    PARTIALLY_PAID("Partially paid"),
    PAID("Paid"),

    /** Withdrawn or voided. The number was issued, so the document stays in the register. */
    CANCELLED("Cancelled");

    private final String label;

    SalesDocumentStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isQuotationFamily() {
        return this == QUOTATION || this == PARTIALLY_TRANSFERRED || this == TRANSFERRED;
    }

    public boolean isCashSaleFamily() {
        return this == CASH_SALES || this == PARTIALLY_PAID || this == PAID;
    }

    /** CUBS_03 rule: a quotation may be edited or deleted only while it is still a quotation. */
    public boolean allowsQuotationEdit() {
        return this == QUOTATION;
    }

    /** CUBS_04 rule: a cash sale may be edited only while no payment has knocked it off. */
    public boolean allowsCashSaleEdit() {
        return this == CASH_SALES;
    }
}
