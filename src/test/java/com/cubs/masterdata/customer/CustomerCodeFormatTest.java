package com.cubs.masterdata.customer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The customer code format rules — CUBS_02. The seeded format is the SQL Accounting style
 * {@code {PREFIX}-{NAME:1}{SEQ:4}}, e.g. 300-A0001, 300-C0001, 300-C0002.
 */
class CustomerCodeFormatTest {

    private static final String DEFAULT = "{PREFIX}-{NAME:1}{SEQ:4}";

    @Test
    @DisplayName("The default format renders the SQL Accounting style 300-A0001")
    void defaultFormatRendersFirstCustomerOfInitial() {
        assertThat(CustomerCodeFormat.validate(DEFAULT)).isEmpty();
        assertThat(CustomerCodeFormat.render(DEFAULT, "300", "HOME FURNISHING & SERVICE", 1))
                .isEqualTo("300-H0001");
        assertThat(CustomerCodeFormat.render(DEFAULT, "300", "CART TECHNOLOGY HUB", 1))
                .isEqualTo("300-C0001");
    }

    @Test
    @DisplayName("The sequence continues from the highest code already issued for the same initial")
    void nextSequenceCountsPerInitial() {
        List<String> existing = List.of(
                "300-A0001", "300-C0001", "300-C0002", "300-C0007",
                "300-D0001", "300-C0100", "300-C0003");

        assertThat(CustomerCodeFormat.nextSequence(DEFAULT, "300", "Acme", existing)).isEqualTo(2);
        assertThat(CustomerCodeFormat.nextSequence(DEFAULT, "300", "Cubs Sdn Bhd", existing))
                .isEqualTo(101);
        assertThat(CustomerCodeFormat.nextSequence(DEFAULT, "300", "Zeta", existing)).isEqualTo(1);
    }

    @Test
    @DisplayName("Inactive, manually typed and unpadded codes are all taken into account")
    void nextSequenceConsidersEveryStoredCode() {
        List<String> existing = List.of("300-C5", "300-c0002", "300-C0001 ");

        assertThat(CustomerCodeFormat.nextSequence(DEFAULT, "300", "Cubs", existing)).isEqualTo(6);
    }

    @Test
    @DisplayName("A name that does not start with a letter still lands in a count group")
    void nonLetterNameUsesX() {
        assertThat(CustomerCodeFormat.render(DEFAULT, "300", "123 Trading", 1))
                .isEqualTo("300-X0001");
        assertThat(CustomerCodeFormat.render(DEFAULT, "300", "  acme", 1))
                .isEqualTo("300-A0001");
        assertThat(CustomerCodeFormat.render(DEFAULT, "300", "Cubs", 3))
                .isEqualTo("300-C0003");
    }

    @Test
    @DisplayName("The prefix and name tokens accept a length; the sequence pads to its width")
    void tokensAndWidths() {
        String format = "{PREFIX:2}-{NAME:3}-{SEQ}";

        assertThat(CustomerCodeFormat.validate(format)).isEmpty();
        assertThat(CustomerCodeFormat.render(format, "300", "Testing Company", 7))
                .isEqualTo("30-TES-0007");
        assertThat(CustomerCodeFormat.render(format, "300", "Testing Company", 12_345))
                .isEqualTo("30-TES-12345");
        assertThat(CustomerCodeFormat.render("{PREFIX}/{SEQ:4}/{NAME}", "300", "Acme", 2))
                .isEqualTo("300/0002/A");
    }

    @Test
    @DisplayName("A format is rejected when it has no running number, two of them, or a malformed token")
    void invalidFormatsAreRejected() {
        assertThat(CustomerCodeFormat.validate("{PREFIX}-{NAME:1}"))
                .contains("The format must contain a running number segment, for example {SEQ:4}.");
        assertThat(CustomerCodeFormat.validate("{SEQ:4}-{SEQ:4}"))
                .contains("The format must contain exactly one running number segment.");
        assertThat(CustomerCodeFormat.validate("{PREFIX}-{SEQ:2}"))
                .contains("The running number needs at least 4 digits.");
        assertThat(CustomerCodeFormat.validate("{PREFIX}-{NAME:0}{SEQ:4}"))
                .contains("The name segment needs at least 1 character.");
        assertThat(CustomerCodeFormat.validate("{PREFIX}-{YEAR}{SEQ:4}"))
                .contains("The format contains a segment that is not recognised.");
        assertThat(CustomerCodeFormat.validate("{PREFIX}-{SEQ:4"))
                .contains("The format contains a stray brace.");
        assertThat(CustomerCodeFormat.validate("  "))
                .contains("The format is required.");
        assertThat(CustomerCodeFormat.validate("{" + "X".repeat(CustomerCodeFormat.MAX_FORMAT_LENGTH)
                + "}{SEQ:4}"))
                .contains("The format shall not exceed 100 characters.");
    }
}
