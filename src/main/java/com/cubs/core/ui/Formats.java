package com.cubs.core.ui;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Display formatting for money, quantities and dates.
 *
 * <p>Money is {@code DECIMAL(12,2)} in the schema and {@link BigDecimal} in Java — never
 * {@code double} — and is always rendered as {@code RM 3,528.00} to match the design frames
 * and the use case spec ("recorded in Malaysian Ringgit (MYR) to two (2) decimal places").</p>
 */
public final class Formats {

    private static final String CURRENCY_PREFIX = "RM ";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm", Locale.ENGLISH);

    private Formats() {
        // Static helpers only.
    }

    public static String money(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        return CURRENCY_PREFIX + decimals().format(value);
    }

    /**
     * The figure without its currency, for a column whose heading already carries it. "RM" belongs in
     * the heading, once, not in every cell.
     */
    public static String amount(BigDecimal value) {
        return decimals().format(value == null ? BigDecimal.ZERO : value);
    }

    /** Quantity is an integer in the schema (max 999,999), shown without decimals. */
    public static String quantity(Integer quantity) {
        return quantity == null ? "0" : integers().format(quantity);
    }

    public static String date(LocalDate value) {
        return value == null ? "" : DATE.format(value);
    }

    public static String dateTime(LocalDateTime value) {
        return value == null ? "" : DATE_TIME.format(value);
    }

    private static DecimalFormat decimals() {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        format.setParseBigDecimal(true);
        return format;
    }

    private static DecimalFormat integers() {
        return new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
    }
}
