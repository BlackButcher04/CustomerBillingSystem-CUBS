package com.cubs.masterdata.documentnumber;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Document-number settings — use case CUBS_09.
 *
 * <p>The format is validated by {@link DocumentNumberFormat} (E-2: it must contain a running
 * number segment of at least four digits). A setting that has already issued a document is
 * deactivated rather than deleted (CUBS_09 rule), so the numbers already in the registry stay
 * explainable.</p>
 */
@Service
public class DocumentNumberService {

    public record Form(DocumentType docType, String docPrefix, String numberFormat,
                       ResetPeriod resetPeriod) {
    }

    private final DocumentNumberSettingRepository repository;
    private final DocumentNumberCounterRepository counters;
    private final NumberGenerator generator;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public DocumentNumberService(DocumentNumberSettingRepository repository,
                                 DocumentNumberCounterRepository counters,
                                 NumberGenerator generator,
                                 AuditService audit,
                                 SessionContext session,
                                 Clock clock) {
        this.repository = repository;
        this.counters = counters;
        this.generator = generator;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<DocumentNumberSetting> all() {
        return repository.findAllByOrderByDocTypeAsc();
    }

    /** The live "next number" preview CUBS_09 step 7 shows (CUBS_09 §7 preview). */
    @Transactional(readOnly = true)
    public String preview(DocumentType type) {
        return generator.previewNext(type);
    }

    /** Renders a not-yet-saved format, so the form can preview while the administrator types. */
    public String previewFormat(String format, String prefix) {
        return generator.preview(format, prefix, 1);
    }

    @Transactional
    public DocumentNumberSetting create(Form rawForm) {
        Form form = normalise(rawForm);
        validate(form, null);

        DocumentNumberSetting setting = new DocumentNumberSetting();
        setting.setDocType(form.docType());
        setting.setDocPrefix(form.docPrefix());
        setting.setNumberFormat(form.numberFormat());
        setting.setResetPeriod(form.resetPeriod());
        setting.setRunningNumber(0);
        setting.setStatus(RecordStatus.ACTIVE);
        setting.setUpdatedAt(LocalDateTime.now(clock));
        setting.setUpdatedBy(session.require().userId());
        repository.save(setting);

        audit.record(AuditEvent.of(ModuleCode.DOCUMENT_NUMBER, AuditAction.DOCUMENT_CREATED)
                .description("Created the number format for " + form.docType().label())
                .newValues("prefix=" + form.docPrefix() + ", format=" + form.numberFormat()
                        + ", reset=" + form.resetPeriod()));

        return setting;
    }

    @Transactional
    public DocumentNumberSetting update(Integer id, Form rawForm) {
        Form form = normalise(rawForm);
        validate(form, id);

        DocumentNumberSetting setting = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED,
                        "The number format no longer exists."));

        String before = "prefix=" + setting.getDocPrefix() + ", format=" + setting.getNumberFormat()
                + ", reset=" + setting.getResetPeriod();

        // CUBS_09 rule: a format change applies only to documents created afterwards, so the
        // existing running number is deliberately left alone.
        setting.setDocPrefix(form.docPrefix());
        setting.setNumberFormat(form.numberFormat());
        setting.setResetPeriod(form.resetPeriod());
        setting.setUpdatedAt(LocalDateTime.now(clock));
        setting.setUpdatedBy(session.require().userId());
        repository.save(setting);

        audit.record(AuditEvent.of(ModuleCode.DOCUMENT_NUMBER, AuditAction.DOCUMENT_UPDATED)
                .description("Updated the number format for " + form.docType().label())
                .oldValues(before)
                .newValues("prefix=" + form.docPrefix() + ", format=" + form.numberFormat()
                        + ", reset=" + form.resetPeriod()));

        return setting;
    }

    /** CUBS_09 rule: a setting that has been used is deactivated instead of deleted. */
    @Transactional
    public void deactivate(Integer id) {
        DocumentNumberSetting setting = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED,
                        "The number format no longer exists."));
        if (setting.getStatus() == RecordStatus.INACTIVE) {
            return;
        }
        setting.setStatus(RecordStatus.INACTIVE);
        setting.setUpdatedAt(LocalDateTime.now(clock));
        setting.setUpdatedBy(session.require().userId());
        repository.save(setting);

        audit.record(AuditEvent.of(ModuleCode.DOCUMENT_NUMBER, AuditAction.DOCUMENT_UPDATED)
                .description("Deactivated the number format for " + setting.getDocType().label())
                .oldValues("status=ACTIVE")
                .newValues("status=INACTIVE"));
    }

    @Transactional(readOnly = true)
    public boolean hasIssued(DocumentType type) {
        return generator.hasIssued(type);
    }

    /**
     * One row of the number-set grid: a period, the number it will issue next, and what that
     * number will look like. The sample is rendered here rather than on the screen, so the form
     * and the audit entry cannot disagree about it.
     */
    public record CounterRow(Integer counterId, int year, Integer month, int nextNumber, String sample) {
    }

    /** What the administrator changed in one row. A null month means a yearly setting. */
    public record CounterEdit(Integer counterId, int year, Integer month, int nextNumber) {
    }

    /** Every period this format has counted in, newest first, plus the period running now. */
    @Transactional(readOnly = true)
    public List<CounterRow> counters(Integer settingId) {
        DocumentNumberSetting setting = requireSetting(settingId);
        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));

        Map<LocalDate, CounterRow> byPeriod = new TreeMap<>(Comparator.reverseOrder());
        for (DocumentNumberCounter counter : counters.findBySettingIdOrderByPeriodStartDesc(settingId)) {
            byPeriod.put(counter.getPeriodStart(), row(setting, counter.getCounterId(),
                    counter.getPeriodStart(), counter.getNextNumber()));
        }

        // The running period is always listed, even before it has issued anything, so a fresh
        // month's next number can be set before that month's first document is written.
        byPeriod.putIfAbsent(running, row(setting, null, running, 1));
        return new ArrayList<>(byPeriod.values());
    }

    /**
     * Sets the year, month or next number of one period.
     *
     * <p>CUBS_09 allowed only the format to be edited; this is a deliberate departure, recorded in
     * {@code docs/schema/deviations.md}. Two rules keep it safe: a period cannot be moved onto a
     * period that already has a counter, and a next number that would reissue an existing number
     * is refused — which is what preserves the screens' promise that a number already issued
     * cannot come back. Only the running and future periods are checked against the registry: an
     * earlier period can no longer issue anything, so editing it is a correction.</p>
     */
    @Transactional
    public CounterRow updateCounter(Integer settingId, CounterEdit edit) {
        DocumentNumberSetting setting = requireSetting(settingId);
        LocalDate periodStart = periodOf(setting, edit.year(), edit.month());

        if (edit.nextNumber() < 1) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "The next number shall be at least one.");
        }

        DocumentNumberCounter existing = edit.counterId() == null
                ? counters.findBySettingIdAndPeriodStart(settingId, periodStart).orElse(null)
                : counters.findById(edit.counterId()).orElseThrow(() -> new CubsException(
                        ErrorCode.UNEXPECTED, "That number set no longer exists."));

        if (existing != null && !settingId.equals(existing.getSettingId())) {
            throw new CubsException(ErrorCode.UNEXPECTED, "That number set belongs to another format.");
        }

        boolean periodTaken = existing == null
                ? counters.existsBySettingIdAndPeriodStart(settingId, periodStart)
                : counters.existsBySettingIdAndPeriodStartAndCounterIdNot(
                        settingId, periodStart, existing.getCounterId());
        if (periodTaken) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "That period already has its own counter. Open that row instead of moving this one onto it.");
        }

        LocalDate running = NumberGenerator.periodStart(setting, LocalDate.now(clock));
        if (!periodStart.isBefore(running)) {
            String candidate = DocumentNumberFormat.render(setting.getNumberFormat(),
                    setting.getDocPrefix(), firstDayOf(periodStart), edit.nextNumber());
            if (generator.isIssued(candidate)) {
                throw new CubsException(ErrorCode.DOCUMENT_NUMBER_DUPLICATE,
                        "The number " + candidate + " has already been issued. "
                                + "Raise the next number until it is unused.");
            }
        }

        String before = existing == null ? "no number set" : "next=" + existing.getNextNumber();

        DocumentNumberCounter counter = existing == null
                ? new DocumentNumberCounter(settingId, periodStart, edit.nextNumber())
                : existing;
        counter.setPeriodStart(periodStart);
        counter.setNextNumber(edit.nextNumber());
        counter.setUpdatedAt(LocalDateTime.now(clock));
        counter.setUpdatedBy(session.require().userId());
        counters.save(counter);

        if (periodStart.equals(running)) {
            setting.setRunningNumber(edit.nextNumber() - 1);
            setting.setUpdatedAt(LocalDateTime.now(clock));
            setting.setUpdatedBy(session.require().userId());
            repository.save(setting);
        }

        audit.record(AuditEvent.of(ModuleCode.DOCUMENT_NUMBER, AuditAction.DOCUMENT_UPDATED)
                .description("Set the next number for " + setting.getDocType().label()
                        + " in " + periodLabel(setting, periodStart))
                .oldValues(before)
                .newValues("next=" + edit.nextNumber()));

        return row(setting, counter.getCounterId(), periodStart, edit.nextNumber());
    }

    private DocumentNumberSetting requireSetting(Integer settingId) {
        return repository.findById(settingId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The number format no longer exists."));
    }

    private LocalDate periodOf(DocumentNumberSetting setting, int year, Integer month) {
        if (year < 2000 || year > 9999) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "The year shall be between 2000 and 9999.");
        }
        if (setting.getResetPeriod() == ResetPeriod.YEARLY) {
            return LocalDate.of(year, 1, 1);
        }
        if (month == null || month < 1 || month > 12) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "The month shall be between 1 and 12.");
        }
        return LocalDate.of(year, month, 1);
    }

    private static LocalDate firstDayOf(LocalDate periodStart) {
        return LocalDate.of(periodStart.getYear(), periodStart.getMonthValue(), 1);
    }

    private CounterRow row(DocumentNumberSetting setting, Integer counterId, LocalDate periodStart,
                           int nextNumber) {
        String sample = DocumentNumberFormat.render(setting.getNumberFormat(), setting.getDocPrefix(),
                firstDayOf(periodStart), nextNumber);
        Integer month = setting.getResetPeriod() == ResetPeriod.MONTHLY
                ? periodStart.getMonthValue()
                : null;
        return new CounterRow(counterId, periodStart.getYear(), month, nextNumber, sample);
    }

    private static String periodLabel(DocumentNumberSetting setting, LocalDate periodStart) {
        return setting.getResetPeriod() == ResetPeriod.MONTHLY
                ? String.format(Locale.ROOT, "%d-%02d", periodStart.getYear(), periodStart.getMonthValue())
                : String.valueOf(periodStart.getYear());
    }

    private Form normalise(Form form) {
        return new Form(
                form.docType(),
                form.docPrefix() == null ? null : form.docPrefix().trim().toUpperCase(Locale.ROOT),
                form.numberFormat() == null ? null : form.numberFormat().trim(),
                form.resetPeriod());
    }

    private void validate(Form form, Integer editingId) {
        // E-1: "All fields are required".
        if (form.docType() == null || isBlank(form.docPrefix())
                || isBlank(form.numberFormat()) || form.resetPeriod() == null) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE);
        }
        if (form.docPrefix().length() > 10) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE,
                    "The prefix shall not exceed 10 characters.");
        }

        // E-2: "The format must contain a running number segment".
        List<String> problems = DocumentNumberFormat.validate(form.numberFormat());
        if (!problems.isEmpty()) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID, String.join(" ", problems));
        }

        boolean prefixTaken = editingId == null
                ? repository.existsByDocPrefixIgnoreCase(form.docPrefix())
                : repository.existsByDocPrefixIgnoreCaseAndSettingIdNot(form.docPrefix(), editingId);
        if (prefixTaken) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "The prefix is already used by another document type.");
        }

        boolean typeTaken = editingId == null
                ? repository.findByDocType(form.docType()).isPresent()
                : repository.existsByDocTypeAndSettingIdNot(form.docType(), editingId);
        if (typeTaken) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID,
                    "That document type already has a number format.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
