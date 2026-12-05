package com.cubs.domain.security;

public enum ModuleCode {

    DASHBOARD("Dashboard"),
    SECURITY("Security"),
    CUSTOMER("Customers"),
    QUOTATION("Quotations"),
    CASH_SALES("Cash Sales"),
    PAYMENT("Payments"),
    SALES_HISTORY("Sales History"),
    REPORT_TEMPLATE("Customize Report"),
    USER_MANAGEMENT("Users"),
    PAYMENT_TYPE("Payment Type"),
    DOCUMENT_NUMBER("Document Number"),
    COMPANY_PROFILE("Company Profile"),
    ACCESS_CONTROL("Access Control"),
    AUDIT_TRAIL("Audit Trail");

    private final String title;

    ModuleCode(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
