package com.cubs.masterdata.documentnumber;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.iam.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The numbering engine.
 *
 * <p>This is shared infrastructure for four use cases, so it is tested harder than the screens:
 * sequential issue, no duplicates, the registry, and the period reset.</p>
 */
@SpringBootTest
@Transactional
class NumberGeneratorTest {

    @Autowired private NumberGenerator generator;
    @Autowired private DocumentNumberSettingRepository settings;
    @Autowired private DocumentNumberRegistryRepository registry;
    @Autowired private DocumentNumberService service;
    @Autowired private Clock clock;
    @Autowired private AppUserRepository users;

    @BeforeEach
    void resetCounter() {
        // Deterministic starting point regardless of what other tests left behind.
        settings.findByDocType(DocumentType.QUOTATION).ifPresent(setting -> {
            setting.setRunningNumber(0);
            setting.setLastResetAt(LocalDateTime.now(clock));
            // A prefix of its own: the registry keeps every number ever issued, so reusing QT
            // would collide with numbers that other tests have already committed.
            setting.setDocPrefix("TST");
            setting.setNumberFormat("TST-{YYYY}{MM}-{SEQ:4}");
            settings.saveAndFlush(setting);
        });

    }

    @Test
    @DisplayName("The first number of a period is one, padded to four digits")
    void issuesFirstNumber() {
        String number = generator.next(DocumentType.QUOTATION);

        LocalDate today = LocalDate.now(clock);
        assertThat(number).isEqualTo(String.format("TST-%d%02d-0001", today.getYear(), today.getMonthValue()));
    }

    @Test
    @DisplayName("Successive calls increment and never repeat")
    void issuesSequentially() {
        String first = generator.next(DocumentType.QUOTATION);
        String second = generator.next(DocumentType.QUOTATION);
        String third = generator.next(DocumentType.QUOTATION);

        assertThat(first).isNotEqualTo(second);
        assertThat(second).isNotEqualTo(third);
        assertThat(first).endsWith("0001");
        assertThat(second).endsWith("0002");
        assertThat(third).endsWith("0003");
    }

    @Test
    @DisplayName("Every issued number is written to the registry")
    void registersIssuedNumbers() {
        long before = registry.countByDocType(DocumentType.QUOTATION);

        String number = generator.next(DocumentType.QUOTATION);

        assertThat(registry.countByDocType(DocumentType.QUOTATION)).isEqualTo(before + 1);
        assertThat(registry.existsByDocumentNumber(number)).isTrue();
    }

    @Test
    @DisplayName("Preview shows the next number without consuming it")
    void previewDoesNotConsume() {
        String preview = generator.previewNext(DocumentType.QUOTATION);
        String issued = generator.next(DocumentType.QUOTATION);

        assertThat(preview).isEqualTo(issued);

        // The preview must not have advanced the counter, so the following issue is the next one.
        assertThat(generator.next(DocumentType.QUOTATION)).endsWith("0002");
    }

    @Test
    @DisplayName("A new month restarts the running number")
    void resetsOnPeriodBoundary() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        setting.setRunningNumber(57);
        setting.setLastResetAt(LocalDateTime.now(clock).minusMonths(2));
        settings.saveAndFlush(setting);

        String number = generator.next(DocumentType.QUOTATION);

        assertThat(number).endsWith("0001");
    }

    @Test
    @DisplayName("A yearly setting does not reset within the same year")
    void yearlySettingKeepsCounting() {
        DocumentNumberSetting payment = settings.findByDocType(DocumentType.PAYMENT).orElseThrow();
        payment.setResetPeriod(ResetPeriod.YEARLY);
        payment.setRunningNumber(10);
        payment.setLastResetAt(LocalDateTime.now(clock).withDayOfYear(1));
        settings.saveAndFlush(payment);

        assertThat(generator.next(DocumentType.PAYMENT)).endsWith("0011");
    }

    @Test
    @DisplayName("An inactive format refuses to issue")
    void inactiveFormatRefuses() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.CASH_SALE).orElseThrow();
        setting.setStatus(com.cubs.core.domain.RecordStatus.INACTIVE);
        settings.saveAndFlush(setting);

        assertThatThrownBy(() -> generator.next(DocumentType.CASH_SALE))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE);
    }

    @Test
    @DisplayName("The service previews a format that has not been saved yet")
    void previewsAnUnsavedFormat() {
        assertThat(service.previewFormat("AB/{YY}{MM}/{SEQ:5}", "AB"))
                .startsWith("AB/")
                .endsWith("/00001");
    }
}
