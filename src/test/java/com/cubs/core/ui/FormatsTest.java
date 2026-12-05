package com.cubs.core.ui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Money is the one thing a billing system must never render ambiguously, so the format is
 * pinned by test rather than trusted to a default locale on the customer's machine.
 */
class FormatsTest {

    @Test
    @DisplayName("Money renders as RM with thousands separators and two decimals")
    void moneyUsesRinggitAndTwoDecimals() {
        assertThat(Formats.money(new BigDecimal("3528"))).isEqualTo("RM 3,528.00");
        assertThat(Formats.money(new BigDecimal("1234567.5"))).isEqualTo("RM 1,234,567.50");
        assertThat(Formats.money(new BigDecimal("0.00"))).isEqualTo("RM 0.00");
        assertThat(Formats.money(new BigDecimal("0.05"))).isEqualTo("RM 0.05");
    }

    @Test
    @DisplayName("A null amount renders as zero rather than throwing")
    void moneyHandlesNull() {
        assertThat(Formats.money(null)).isEqualTo("RM 0.00");
    }

    @Test
    @DisplayName("Formatting is locale-independent (no comma decimal separator)")
    void moneyIgnoresMachineLocale() {
        String rendered = Formats.money(new BigDecimal("999.9"));
        assertThat(rendered).isEqualTo("RM 999.90");
        assertThat(rendered).doesNotContain("999,90");
    }

    @Test
    @DisplayName("Quantity has no decimals")
    void quantityIsWhole() {
        assertThat(Formats.quantity(200)).isEqualTo("200");
        assertThat(Formats.quantity(999999)).isEqualTo("999,999");
        assertThat(Formats.quantity(null)).isEqualTo("0");
    }

    @Test
    @DisplayName("Dates use the design's dd MMM yyyy form")
    void datesMatchTheDesign() {
        assertThat(Formats.date(LocalDate.of(2026, 12, 5))).isEqualTo("05 Dec 2026");
        assertThat(Formats.dateTime(LocalDateTime.of(2026, 12, 5, 21, 6)))
                .isEqualTo("05 Dec 2026, 21:06");
    }
}
