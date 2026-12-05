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
 * <p>Uniqueness is protected twice: the counter row is write-locked for the duration of the
 * transaction, and {@code document_number_registry} has a unique constraint on the number as a
 * backstop.</p>
 */
@Service
public class NumberGenerator {

    private final DocumentNumberSettingRepository settings;
    private final DocumentNumberRegistryRepository registry;
    private final Clock clock;

    public NumberGenerator(DocumentNumberSettingRepository settings,
                           DocumentNumberRegistryRepository registry,
                           Clock clock) {
        this.settings = settings;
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
        needReset(setting, today).ifPresent(reset -> {
            setting.setRunningNumber(0);
            setting.setLastResetAt(LocalDateTime.now(clock));
        });

        int sequence = setting.getRunningNumber() + 1;
        setting.setRunningNumber(sequence);
        setting.setUpdatedAt(LocalDateTime.now(clock));
        settings.save(setting);

        String number = DocumentNumberFormat.render(
                setting.getNumberFormat(), setting.getDocPrefix(), today, sequence);

        registry.save(new DocumentNumberRegistry(number, type, LocalDateTime.now(clock)));
        return number;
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
        int sequence = needReset(setting, today).isPresent() ? 1 : setting.getRunningNumber() + 1;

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

    /** Whether the running number must go back to zero before the next issue. */
    private java.util.Optional<LocalDate> needReset(DocumentNumberSetting setting, LocalDate today) {
        LocalDate periodStart = setting.getResetPeriod() == ResetPeriod.MONTHLY
                ? today.withDayOfMonth(1)
                : today.withDayOfYear(1);

        if (setting.getLastResetAt() == null) {
            // First use of a fresh setting: start counting, but do not throw away an existing
            // value that an administrator may have set deliberately.
            return java.util.Optional.empty();
        }
        LocalDate lastReset = setting.getLastResetAt().toLocalDate();
        return lastReset.isBefore(periodStart) ? java.util.Optional.of(periodStart) : java.util.Optional.empty();
    }

    /** True when this document type has ever issued a number. */
    @Transactional(readOnly = true)
    public boolean hasIssued(DocumentType type) {
        return registry.countByDocType(type) > 0;
    }
}
