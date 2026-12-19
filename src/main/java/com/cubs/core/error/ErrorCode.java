package com.cubs.core.error;

/**
 * Every user-facing failure the system can produce, paired with the message key that
 * carries the exact wording required by the use case spec.
 *
 * <p>The spec fixes the text of every exceptional flow ("Invalid username or password",
 * "This document number is already used", and so on), and those strings are acceptance
 * criteria. Keeping them behind enum keys — resolved from {@code messages/*.properties} —
 * means a test can assert the literal copy without hard-coding it in two places.</p>
 */
public enum ErrorCode {

    // ---- CUBS_01 Login ----
    EMPTY_CREDENTIALS("login.empty"),
    INVALID_CREDENTIALS("login.invalid"),
    ACCOUNT_LOCKED("login.locked"),
    ACCOUNT_INACTIVE("login.inactive"),
    PASSWORD_CHANGE_REQUIRED("login.passwordChangeRequired"),

    // ---- Credentials and accounts ----
    PASSWORD_POLICY("password.policy"),
    PASSWORD_MISMATCH("password.mismatch"),
    DUPLICATE_USERNAME("user.duplicate"),
    USER_IN_USE("user.inUse"),

    // ---- CUBS_02 Customer ----
    CUSTOMER_INCOMPLETE("customer.incomplete"),
    CUSTOMER_DUPLICATE("customer.duplicate"),
    CUSTOMER_IN_USE("customer.inUse"),
    CUSTOMER_CODE_INVALID("customer.codeInvalid"),
    CUSTOMER_CODE_DUPLICATE("customer.codeDuplicate"),

    // ---- CUBS_03 / CUBS_04 Documents ----
    DOCUMENT_INCOMPLETE("document.incomplete"),
    DOCUMENT_NUMBER_DUPLICATE("document.numberDuplicate"),

    // ---- CUBS_13 Transfer ----
    TRANSFER_QUANTITY_INVALID("transfer.quantityInvalid"),
    QUOTATION_ALREADY_TRANSFERRED("transfer.alreadyTransferred"),

    // ---- CUBS_05 Payment ----
    PAYMENT_INCOMPLETE("payment.incomplete"),
    PAYMENT_EXCEEDS_OUTSTANDING("payment.exceedsOutstanding"),
    PAYMENT_IN_USE("payment.inUse"),

    // ---- CUBS_06 / CUBS_12 Queries ----
    NO_SALES_RECORD("history.empty"),
    NO_AUDIT_RECORD("audit.empty"),

    // ---- CUBS_07 Users ----
    USER_INCOMPLETE("user.incomplete"),

    // ---- CUBS_08 Payment type ----
    PAYMENT_TYPE_INCOMPLETE("paymentType.incomplete"),
    PAYMENT_TYPE_DUPLICATE("paymentType.duplicate"),
    PAYMENT_TYPE_IN_USE("paymentType.inUse"),

    // ---- CUBS_09 Document number ----
    DOCUMENT_NUMBER_INCOMPLETE("number.incomplete"),
    DOCUMENT_NUMBER_FORMAT_INVALID("number.formatInvalid"),

    // ---- CUBS_10 Company profile ----
    COMPANY_INCOMPLETE("company.incomplete"),
    COMPANY_LOGO_INVALID("company.logoInvalid"),

    // ---- CUBS_11 Access control ----
    ACCESS_CONTROL_INVALID("access.invalid"),

    // ---- CUBS_14 Report templates ----
    TEMPLATE_INCOMPLETE("template.incomplete"),
    TEMPLATE_DUPLICATE("template.duplicate"),
    TEMPLATE_DOES_NOT_FIT("template.doesNotFit"),
    TEMPLATE_PROTECTED("template.protected"),

    // ---- Generic ----
    UNEXPECTED("error.unexpected"),
    DATABASE_UNAVAILABLE("error.database");

    private final String messageKey;

    ErrorCode(String messageKey) {
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
