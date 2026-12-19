package com.cubs.reporting.template;

import java.util.List;

/**
 * A field that can be printed on a document or report.
 *
 * @param key           stable identifier, stored in {@code report_template_column.field_key}
 * @param label         heading printed above the column
 * @param widthMm       suggested column width on paper
 * @param required      true for the fields CUBS_14 says must stay visible on the first page
 *                      ("the document number, the customer name and the total amount")
 */
public record ReportField(String key, String label, int widthMm, boolean required) {

    public static ReportField of(String key, String label, int widthMm) {
        return new ReportField(key, label, widthMm, false);
    }

    public static ReportField required(String key, String label, int widthMm) {
        return new ReportField(key, label, widthMm, true);
    }

    /** The catalogue for a document or report type. */
    public static List<ReportField> catalogue(ReportTemplateKey type) {
        return switch (type) {
            case QUOTATION -> List.of(
                    required("documentNumber", "Document no.", 32),
                    ReportField.of("date", "Date", 20),
                    required("customer", "Customer", 44),
                    ReportField.of("attention", "Attention", 30),
                    ReportField.of("ref1", "Ref 1", 26),
                    ReportField.of("ref2", "Ref 2", 26),
                    ReportField.of("validUntil", "Valid until", 22),
                    ReportField.of("description", "Description", 52),
                    ReportField.of("uom", "UOM", 14),
                    ReportField.of("quantity", "Qty", 14),
                    ReportField.of("unitPrice", "Unit price", 24),
                    ReportField.of("totalPrice", "Line total", 26),
                    required("total", "Total", 26));

            case CASH_SALE -> List.of(
                    required("documentNumber", "Document no.", 32),
                    ReportField.of("date", "Date", 20),
                    required("customer", "Customer", 44),
                    ReportField.of("attention", "Attention", 30),
                    ReportField.of("description", "Description", 52),
                    ReportField.of("uom", "UOM", 14),
                    ReportField.of("quantity", "Qty", 14),
                    ReportField.of("unitPrice", "Unit price", 24),
                    ReportField.of("totalPrice", "Line total", 26),
                    required("total", "Total", 26),
                    ReportField.of("outstanding", "Outstanding", 26),
                    ReportField.of("status", "Status", 26));

            case PAYMENT_RECEIPT -> List.of(
                    required("documentNumber", "Receipt no.", 32),
                    ReportField.of("date", "Date", 20),
                    required("customer", "Customer", 44),
                    ReportField.of("paymentType", "Payment type", 28),
                    ReportField.of("description", "Description", 46),
                    ReportField.of("billNumber", "Bill no.", 30),
                    ReportField.of("knockedOff", "Knocked off", 26),
                    ReportField.of("remaining", "Remaining", 26),
                    required("amount", "Amount", 26));

            case SALES_HISTORY -> List.of(
                    required("documentNumber", "Document no.", 34),
                    ReportField.of("date", "Date", 20),
                    required("customer", "Customer", 46),
                    ReportField.of("ref1", "Ref 1", 26),
                    ReportField.of("ref2", "Ref 2", 26),
                    ReportField.of("type", "Type", 22),
                    ReportField.of("description", "Description", 50),
                    required("total", "Total", 26),
                    ReportField.of("status", "Status", 28));
        };
    }

    public static List<String> defaultKeys(ReportTemplateKey type) {
        return catalogue(type).stream().map(ReportField::key).toList();
    }

    public static ReportField find(ReportTemplateKey type, String key) {
        return catalogue(type).stream()
                .filter(field -> field.key().equals(key))
                .findFirst()
                .orElse(new ReportField(key, key, 24, false));
    }
}
