package com.cubs.reporting.template;

/** The four document and report types CUBS_14 lets the user customise. */
public enum ReportTemplateKey {

    QUOTATION("Quotation"),
    CASH_SALE("Cash Sale"),
    PAYMENT_RECEIPT("Payment Receipt"),
    SALES_HISTORY("Sales History");

    private final String label;

    ReportTemplateKey(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
