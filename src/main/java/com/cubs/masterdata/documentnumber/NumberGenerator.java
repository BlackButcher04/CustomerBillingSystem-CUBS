package com.cubs.masterdata.documentnumber;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Issues the next document number for a document type.
 *
 * <p>Shared infrastructure: CUBS_03 (quotation), CUBS_04 (cash sale), CUBS_13 (transfer) and
 * CUBS_05 (payment) all call this, which is why it is not part of any one of their packages.</p>
 *
 * <p>Uniqueness is protected twice: the setting row is write-locked for the duration of the
 * transaction, and {@code document_number_registry} has a unique constraint on the number as a
 * backstop.</p>
 *
 * <p>Since V14 the counter itself belongs to a period rather than to the setting, so a period
 * that has ended keeps its last number instead of being overwritten by the next one. The setting
 * row is still what serialises issuance — one lock, not two.</p>
 */
@Service
public class NumberGenerator {

    private final DocumentNumberSettingRepository settings;
    private final DocumentNumberCounterRepository counters;
    private final DocumentNumberRegistryRepository registry;
    private final Clock clock;

    public NumberGenerator(DocumentNumberSettingRepository settings,
                           DocumentNumberCounterRepository counters,
                           DocumentNumberRegistryRepository registry,
                           Clock clock) {
        this.settings = settings;
        this.counters = counters;
        this.registry = registry;
        this.clock = clock;
    }

    /**
     * Reserves and registers the next number. Must run inside the caller's transaction so that a
     * failure to save the document also releases the number.
     */
    @Transactional
    public String next(DocumentType type) {
        DocumentNumberSetting setting = settings.lockByDocType(type)
                .orElseThrow(() -> new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE,
                        "No document number format is defined for " + type.label() + "."));

        if (!setting.getStatus().isActive()) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE,
                    "The document number format for " + type.label() + " is inactive.");
        }

        LocalDate today = LocalDate.now(clock);
        LocalDate periodStart = periodStart(setting, today);

        DocumentNumberCounter counter = counters
                .findBySettingIdAndPeriodStart(setting.getSettingId(), periodStart)
                .orElseGet(() -> startNewPeriod(setting, periodStart));

        int sequence = counter.getNextNumber();
        counter.setNextNumber(sequence + 1);
        counter.setUpdatedAt(LocalDateTime.now(clock));
        counters.save(counter);

        // The single counter the ERD defines stays as a mirror of the running period, so the
        // document-number list and anything else reading running_number keeps its meaning.
        setting.setRunningNumber(sequence);
        setting.setUpdatedAt(LocalDateTime.now(clock));
        settings.save(setting);

        String number = DocumentNumberFormat.render(
                setting.getNumberFormat(), setting.getDocPrefix(), today, sequence);

        registry.save(new DocumentNumberRegistry(number, type, LocalDateTime.now(clock)));
        return number;
    }

    /** A period with no row yet starts at one, and the mirror records when it began. */
    private DocumentNumberCounter startNewPeriod(DocumentNumberSetting setting, LocalDate periodStart) {
        setting.setLastResetAt(LocalDateTime.now(clock));
        return new DocumentNumberCounter(setting.getSettingId(), periodStart, 1);
    }

    /**
     * What the next number will look like, without consuming it — the live preview CUBS_09
     * step 7 shows after saving a format.
     */
    @Transactional(readOnly = true)
    public String previewNext(DocumentType type) {
        DocumentNumberSetting setting = settings.findByDocType(type)
                .orElseThrow(() -> new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE,
                        "No document number format is defined for " + type.label() + "."));

        LocalDate today = LocalDate.now(clock);
        int sequence = counters
                .findBySettingIdAndPeriodStart(setting.getSettingId(), periodStart(setting, today))
                .map(DocumentNumberCounter::getNextNumber)
                .orElse(1);

        return DocumentNumberFormat.render(
                setting.getNumberFormat(), setting.getDocPrefix(), today, sequence);
    }

    /**
     * Reserves a number the user typed instead of generating one.
     *
     * <p>CUBS_03/04 rule: the number is filled in automatically "but remains changeable by the
     * user before the document is saved". A supplied number still has to be unique across every
     * document, so it goes through the same registry.</p>
     */
    @Transactional
    public String reserve(DocumentType type, String requested) {
        if (requested == null || requested.isBlank()) {
            return next(type);
        }
        String clean = requested.trim();

        // E-2: "This document number is already used".
        if (registry.existsByDocumentNumber(clean)) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_DUPLICATE);
        }
        registry.save(new DocumentNumberRegistry(clean, type, LocalDateTime.now(clock)));
        return clean;
    }

    /** Renders a candidate format without saving it, for the form's preview. */
    public String preview(String format, String prefix, int sequence) {
        return DocumentNumberFormat.render(format, prefix, LocalDate.now(clock), sequence);
    }

    /**
     * Whether this exact number has ever been issued by any document type.
     *
     * <p>Used by the number-set form to refuse a next number that would reissue an existing one,
     * which is what keeps the screen's promise that a number already issued cannot come back.</p>
     */
    @Transactional(readOnly = true)
    public boolean isIssued(String number) {
        return registry.existsByDocumentNumber(number);
    }

    /** The first day of the period {@code date} falls in, for this setting. */
    public static LocalDate periodStart(DocumentNumberSetting setting, LocalDate date) {
        return setting.getResetPeriod() == ResetPeriod.MONTHLY
                ? date.withDayOfMonth(1)
                : date.withDayOfYear(1);
    }

    /** True when this document type has ever issued a number. */
    @Transactional(readOnly = true)
    public boolean hasIssued(DocumentType type) {
        return registry.countByDocType(type) > 0;
    }
}
