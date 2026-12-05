package com.cubs.masterdata.documentnumber;

/** The three document types the numbering engine serves (CUBS_09). */
public enum DocumentType {

    QUOTATION("Quotation"),
    CASH_SALE("Cash Sale"),
    PAYMENT("Payment");

    private final String label;

    DocumentType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
