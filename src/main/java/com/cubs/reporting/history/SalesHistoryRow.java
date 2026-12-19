package com.cubs.reporting.history;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of the sales history: a quotation, a cash sale or a payment (CUBS_06).
 *
 * @param type one of "Quotation", "Cash sale" or "Payment", as the specification names them
 */
public record SalesHistoryRow(
        String documentNumber,
        LocalDate date,
        String customer,
        String ref1,
        String ref2,
        String type,
        String description,
        BigDecimal total,
        String status) {
}
