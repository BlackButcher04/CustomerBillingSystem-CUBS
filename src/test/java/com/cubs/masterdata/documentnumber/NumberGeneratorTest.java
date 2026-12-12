package com.cubs.masterdata.documentnumber;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The numbering engine.
 *
 * <p>This is shared infrastructure for four use cases, so it is tested harder than the screens:
 * sequential issue, no duplicates, the registry, the period reset, and — since V14 — that a period
 * which has ended keeps its number and that an administrator may set the next one.</p>
 */
@SpringBootTest
@Transactional
class NumberGeneratorTest {

    @Autowired private NumberGenerator generator;
    @Autowired private DocumentNumberSettingRepository settings;
    @Autowired private DocumentNumberCounterRepository counters;
    @Autowired private DocumentNumberRegistryRepository registry;
    @Autowired private DocumentNumberService service;
    @Autowired private SessionContext session;
    @Autowired private Clock clock;

    @BeforeEach
    void resetCounter() {
        signInAsAdmin();

        // Deterministic starting point regardless of what other tests left behind.
        settings.findByDocType(DocumentType.QUOTATION).ifPresent(setting -> {
            setting.setRunningNumber(0);
            setting.setLastResetAt(LocalDateTime.now(clock));
            // A prefix of its own: the registry keeps every number ever issued, so reusing QT
            // would collide with numbers that other tests have already committed.
            setting.setDocPrefix("TST");
            setting.setNumberFormat("TST-{YYYY}{MM}-{SEQ:4}");
            settings.saveAndFlush(setting);

            // V14: the counter is now a row of its own, so clearing running_number is not enough.
            LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));
            counters.findBySettingIdAndPeriodStart(setting.getSettingId(), running)
                    .ifPresent(counters::delete);
            counters.flush();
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
        LocalDate lastMonth = LocalDate.now(clock).minusMonths(1).withDayOfMonth(1);
        seed(setting, lastMonth, 58);

        String number = generator.next(DocumentType.QUOTATION);

        assertThat(number).endsWith("0001");
    }

    @Test
    @DisplayName("A period that has ended keeps the number it had reached")
    void finishedPeriodKeepsItsNumber() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        LocalDate lastMonth = LocalDate.now(clock).minusMonths(1).withDayOfMonth(1);
        seed(setting, lastMonth, 58);

        generator.next(DocumentType.QUOTATION);
        generator.next(DocumentType.QUOTATION);

        // Before V14 the rollover overwrote this: the old number was destroyed and the grid the
        // owner asked for could never have shown a finished period.
        assertThat(counters.findBySettingIdAndPeriodStart(setting.getSettingId(), lastMonth))
                .hasValueSatisfying(counter -> assertThat(counter.getNextNumber()).isEqualTo(58));
    }

    @Test
    @DisplayName("A yearly setting does not reset within the same year")
    void yearlySettingKeepsCounting() {
        DocumentNumberSetting payment = settings.findByDocType(DocumentType.PAYMENT).orElseThrow();
        payment.setResetPeriod(ResetPeriod.YEARLY);
        payment.setRunningNumber(10);
        payment.setLastResetAt(LocalDateTime.now(clock).withDayOfYear(1));
        settings.saveAndFlush(payment);

        seed(payment, NumberGenerator.periodStart(payment, LocalDate.now(clock)), 11);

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

    @Test
    @DisplayName("The next number the administrator sets is the one that is issued")
    void administratorSetsTheNextNumber() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));

        DocumentNumberService.CounterRow row = service.updateCounter(setting.getSettingId(),
                new DocumentNumberService.CounterEdit(null, running.getYear(), running.getMonthValue(), 100));

        assertThat(row.sample()).endsWith("0100");
        assertThat(row.nextNumber()).isEqualTo(100);

        // The ERD's single counter stays truthful as a mirror of the running period. It records
        // the last number issued, so it sits one behind the next number.
        assertThat(settings.findByDocType(DocumentType.QUOTATION).orElseThrow().getRunningNumber())
                .isEqualTo(99);

        assertThat(generator.next(DocumentType.QUOTATION)).endsWith("0100");
        assertThat(settings.findByDocType(DocumentType.QUOTATION).orElseThrow().getRunningNumber())
                .isEqualTo(100);
    }

    @Test
    @DisplayName("A next number that has already been issued is refused")
    void reissuedNumberIsRefused() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        generator.next(DocumentType.QUOTATION);
        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));

        assertThatThrownBy(() -> service.updateCounter(setting.getSettingId(),
                new DocumentNumberService.CounterEdit(null, running.getYear(), running.getMonthValue(), 1)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_DUPLICATE);
    }

    @Test
    @DisplayName("A number set cannot be moved onto a period that already has one")
    void movingOntoAnExistingPeriodIsRefused() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));
        DocumentNumberCounter lastMonthRow = seed(setting, running.minusMonths(1), 5);
        seed(setting, running, 3);

        assertThatThrownBy(() -> service.updateCounter(setting.getSettingId(),
                new DocumentNumberService.CounterEdit(lastMonthRow.getCounterId(),
                        running.getYear(), running.getMonthValue(), 5)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID);
    }

    @Test
    @DisplayName("The number sets list the running period before it has issued anything")
    void numberSetsIncludeTheRunningPeriod() {
        DocumentNumberSetting setting = settings.findByDocType(DocumentType.QUOTATION).orElseThrow();
        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));

        List<DocumentNumberService.CounterRow> rows = service.counters(setting.getSettingId());

        assertThat(rows).anySatisfy(row -> {
            assertThat(row.year()).isEqualTo(running.getYear());
            assertThat(row.month()).isEqualTo(running.getMonthValue());
            assertThat(row.nextNumber()).isEqualTo(1);
            assertThat(row.sample()).isEqualTo("TST-" + running.getYear()
                    + String.format("%02d", running.getMonthValue()) + "-0001");
        });
    }

    private DocumentNumberCounter seed(DocumentNumberSetting setting, LocalDate periodStart, int nextNumber) {
        DocumentNumberCounter counter = counters
                .findBySettingIdAndPeriodStart(setting.getSettingId(), periodStart)
                .orElseGet(() -> new DocumentNumberCounter(setting.getSettingId(), periodStart, nextNumber));
        counter.setNextNumber(nextNumber);
        return counters.saveAndFlush(counter);
    }

    private void signInAsAdmin() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));
    }
}
