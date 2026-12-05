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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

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
    private final NumberGenerator generator;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public DocumentNumberService(DocumentNumberSettingRepository repository,
                                 NumberGenerator generator,
                                 AuditService audit,
                                 SessionContext session,
                                 Clock clock) {
        this.repository = repository;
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
