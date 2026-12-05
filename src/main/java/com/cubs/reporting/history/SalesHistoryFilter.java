package com.cubs.reporting.history;

import java.time.LocalDate;

/**
 * CUBS_06 step 4: filter "by date range, customer, document type or status".
 *
 * @param documentType null or {@link DocumentKind#ALL} means every kind
 */
public record SalesHistoryFilter(
        LocalDate from,
        LocalDate to,
        Integer customerId,
        DocumentKind documentType,
        String status) {

    public enum DocumentKind {
        ALL("All types"),
        QUOTATION("Quotation"),
        CASH_SALE("Cash sale"),
        PAYMENT("Payment");

        private final String label;

        DocumentKind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static SalesHistoryFilter none() {
        return new SalesHistoryFilter(null, null, null, DocumentKind.ALL, null);
    }
}
