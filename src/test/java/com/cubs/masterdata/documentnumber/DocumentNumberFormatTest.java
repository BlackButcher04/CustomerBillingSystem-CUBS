package com.cubs.masterdata.documentnumber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The format language seeded by V2 and edited by CUBS_09.
 */
class DocumentNumberFormatTest {

    private static final LocalDate DEC_2026 = LocalDate.of(2026, 12, 5);

    @Test
    @DisplayName("The seeded format renders prefix, year, month and a padded sequence")
    void rendersSeededFormat() {
        assertThat(DocumentNumberFormat.render("QT-{YYYY}{MM}-{SEQ:4}", "QT", DEC_2026, 1))
                .isEqualTo("QT-202612-0001");
        assertThat(DocumentNumberFormat.render("CS-{YYYY}{MM}-{SEQ:4}", "CS", DEC_2026, 42))
                .isEqualTo("CS-202612-0042");
    }

    @Test
    @DisplayName("Every supported token is substituted")
    void rendersEveryToken() {
        assertThat(DocumentNumberFormat.render("{PREFIX}/{YYYY}/{YY}/{MM}/{DD}/{SEQ:4}",
                        "PM", DEC_2026, 7))
                .isEqualTo("PM/2026/26/12/05/0007");
    }

    @Test
    @DisplayName("A sequence wider than its padding keeps every digit")
    void sequenceOverflowKeepsAllDigits() {
        assertThat(DocumentNumberFormat.render("{SEQ:4}", "X", DEC_2026, 12345))
                .isEqualTo("12345");
    }

    @Test
    @DisplayName("Missing digits default to four")
    void bareSequenceDefaultsToFourDigits() {
        assertThat(DocumentNumberFormat.render("{SEQ}", "X", DEC_2026, 3)).isEqualTo("0003");
    }

    @Test
    @DisplayName("E-2: a format without a running number segment is invalid")
    void requiresRunningNumber() {
        assertThat(DocumentNumberFormat.validate("QT-{YYYY}{MM}"))
                .anyMatch(problem -> problem.contains("running number"));
        assertThat(DocumentNumberFormat.isValid("QT-{YYYY}{MM}")).isFalse();
    }

    @Test
    @DisplayName("E-2: the running number must hold at least four digits")
    void requiresFourDigitSequence() {
        assertThat(DocumentNumberFormat.validate("QT-{SEQ:2}"))
                .anyMatch(problem -> problem.contains("at least 4"));
        assertThat(DocumentNumberFormat.isValid("QT-{SEQ:4}")).isTrue();
    }

    @Test
    @DisplayName("E-2: an unrecognised segment is rejected")
    void rejectsUnknownToken() {
        assertThat(DocumentNumberFormat.validate("{SEQ:4}-{BANANA}"))
                .anyMatch(problem -> problem.contains("not recognised"));
    }

    @Test
    @DisplayName("A blank format is invalid")
    void rejectsBlank() {
        assertThat(DocumentNumberFormat.validate("")).hasSize(1);
        assertThat(DocumentNumberFormat.validate(null)).hasSize(1);
    }
}
