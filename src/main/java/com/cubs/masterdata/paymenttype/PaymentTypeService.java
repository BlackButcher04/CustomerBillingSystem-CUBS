package com.cubs.masterdata.paymenttype;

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
 * Payment methods — use case CUBS_08.
 *
 * <p>Records are deactivated rather than deleted, which is the design's "deactivate-not-delete"
 * rule and satisfies CUBS_08 A-2: a type that a payment refers to is kept so the existing record
 * still reads correctly, and it simply disappears from the picker.</p>
 */
@Service
public class PaymentTypeService {

    /**
     * @param code        stored uppercase; at most ten characters
     * @param typeName    at most fifty characters
     * @param description at most two hundred characters
     */
    public record Form(String code, String typeName, String description) {
    }

    private final PaymentTypeRepository repository;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public PaymentTypeService(PaymentTypeRepository repository, AuditService audit,
                              SessionContext session, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PaymentType> all() {
        return repository.findAllByOrderByCodeAsc();
    }

    /** The picker in CUBS_05 only offers active types (CUBS_05 constraint). */
    @Transactional(readOnly = true)
    public List<PaymentType> active() {
        return repository.findByStatusOrderByCodeAsc(RecordStatus.ACTIVE);
    }

    @Transactional
    public PaymentType create(Form form) {
        Form clean = normalise(form);
        validate(clean, null);

        PaymentType type = new PaymentType();
        type.setCode(clean.code());
        type.setTypeName(clean.typeName());
        type.setDescription(clean.description());
        type.setStatus(RecordStatus.ACTIVE);
        type.setCreatedAt(LocalDateTime.now(clock));
        type.setCreatedBy(session.require().userId());
        repository.save(type);

        audit.record(AuditEvent.of(ModuleCode.PAYMENT_TYPE, AuditAction.DOCUMENT_CREATED)
                .description("Created payment type '" + type.getCode() + "'")
                .newValues("code=" + type.getCode() + ", name=" + type.getTypeName()));

        return type;
    }

    @Transactional
    public PaymentType update(Integer id, Form form) {
        Form clean = normalise(form);
        validate(clean, id);

        PaymentType type = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The payment type no longer exists."));

        String before = "code=" + type.getCode() + ", name=" + type.getTypeName()
                + ", description=" + type.getDescription();

        type.setCode(clean.code());
        type.setTypeName(clean.typeName());
        type.setDescription(clean.description());
        type.setUpdatedAt(LocalDateTime.now(clock));
        type.setUpdatedBy(session.require().userId());
        repository.save(type);

        audit.record(AuditEvent.of(ModuleCode.PAYMENT_TYPE, AuditAction.DOCUMENT_UPDATED)
                .description("Updated payment type '" + type.getCode() + "'")
                .oldValues(before)
                .newValues("code=" + type.getCode() + ", name=" + type.getTypeName()
                        + ", description=" + type.getDescription()));

        return type;
    }

    @Transactional
    public void deactivate(Integer id) {
        PaymentType type = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The payment type no longer exists."));
        if (type.getStatus() == RecordStatus.INACTIVE) {
            return;
        }
        type.setStatus(RecordStatus.INACTIVE);
        type.setUpdatedAt(LocalDateTime.now(clock));
        type.setUpdatedBy(session.require().userId());
        repository.save(type);

        audit.record(AuditEvent.of(ModuleCode.PAYMENT_TYPE, AuditAction.DOCUMENT_UPDATED)
                .description("Deactivated payment type '" + type.getCode() + "'")
                .oldValues("status=ACTIVE")
                .newValues("status=INACTIVE"));
    }

    private Form normalise(Form form) {
        return new Form(
                upper(form.code()),
                trim(form.typeName()),
                trim(form.description()));
    }

    private void validate(Form form, Integer editingId) {
        // E-1: "All fields are required".
        if (isBlank(form.code()) || isBlank(form.typeName()) || isBlank(form.description())) {
            throw new CubsException(ErrorCode.PAYMENT_TYPE_INCOMPLETE);
        }
        if (form.code().length() > 10) {
            throw new CubsException(ErrorCode.PAYMENT_TYPE_INCOMPLETE,
                    "The payment type code shall not exceed 10 characters.");
        }
        if (form.typeName().length() > 50) {
            throw new CubsException(ErrorCode.PAYMENT_TYPE_INCOMPLETE,
                    "The payment type name shall not exceed 50 characters.");
        }
        if (form.description().length() > 200) {
            throw new CubsException(ErrorCode.PAYMENT_TYPE_INCOMPLETE,
                    "The description shall not exceed 200 characters.");
        }
        // E-2: "This payment type code is already used".
        boolean duplicate = editingId == null
                ? repository.existsByCodeIgnoreCase(form.code())
                : repository.existsByCodeIgnoreCaseAndPaymentTypeIdNot(form.code(), editingId);
        if (duplicate) {
            throw new CubsException(ErrorCode.PAYMENT_TYPE_DUPLICATE);
        }
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
