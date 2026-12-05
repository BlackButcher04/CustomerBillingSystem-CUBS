package com.cubs.reporting.template;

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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Report and print layouts — use case CUBS_14.
 *
 * <p>Rules enforced here, in the specification's own terms:</p>
 * <ul>
 *   <li>E-1 "at least one column must be selected and the template name is required";</li>
 *   <li>E-2 "this template name is already used" — per document or report type;</li>
 *   <li>E-3 the selected content must fit the paper: eight columns on A5, sixteen on A4;</li>
 *   <li>"the document number, the customer name and the total amount shall remain visible on the
 *       first page", so those fields cannot be removed;</li>
 *   <li>a USER template applies only to that user, an ADMIN template may become the default for
 *       everyone, and the system default is never edited or deleted — only reset.</li>
 * </ul>
 */
@Service
public class ReportTemplateService {

    public record Form(String templateName, PaperSize paperSize, String headerText, String footerText,
                       List<String> fieldKeys) {
    }

    private final ReportTemplateRepository templates;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public ReportTemplateService(ReportTemplateRepository templates, AuditService audit,
                                 SessionContext session, Clock clock) {
        this.templates = templates;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReportTemplate> forType(ReportTemplateKey key, Integer userId) {
        List<ReportTemplate> all = new ArrayList<>(
                templates.findByTemplateKeyAndTemplateScopeOrderByTemplateNameAsc(key, ReportTemplate.SCOPE_SYSTEM));
        if (userId != null) {
            all.addAll(templates.findByTemplateKeyAndOwnerUserIdOrderByTemplateNameAsc(key, userId));
        }
        return all;
    }

    /**
     * The layout that applies to this user right now: their own default if they have one,
     * otherwise the system default.
     */
    @Transactional(readOnly = true)
    public ReportTemplate effective(ReportTemplateKey key, Integer userId) {
        if (userId != null) {
            var own = templates.findFirstByTemplateKeyAndOwnerUserIdAndDefaultTemplateTrue(key, userId);
            if (own.isPresent()) {
                return own.get();
            }
        }
        return templates.findFirstByTemplateKeyAndTemplateScopeAndDefaultTemplateTrue(
                        key, ReportTemplate.SCOPE_SYSTEM)
                .orElseGet(() -> forType(key, userId).stream().findFirst()
                        .orElseThrow(() -> new CubsException(ErrorCode.TEMPLATE_INCOMPLETE,
                                "No layout exists for " + key.label() + ". Reset it to the system default.")));
    }

    @Transactional(readOnly = true)
    public ReportTemplate load(Integer templateId) {
        return templates.findById(templateId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The template no longer exists."));
    }

    /** The field keys a layout prints, falling back to the catalogue when it stores none. */
    public List<String> printedFields(ReportTemplate template) {
        List<String> stored = template.visibleFieldKeys();
        return stored.isEmpty() ? ReportField.defaultKeys(template.getTemplateKey()) : stored;
    }

    /**
     * Edits a template the user owns. A SYSTEM template is never edited: CUBS_14 rule says the
     * system default is restored only through Reset, so the caller must save a copy instead.
     */
    @Transactional
    public ReportTemplate save(Integer templateId, Form form) {
        ReportTemplate template = load(templateId);
        if (template.isSystemScope()) {
            throw new CubsException(ErrorCode.TEMPLATE_DUPLICATE,
                    "The system layout cannot be changed. Save a copy instead.");
        }
        if (!session.require().userId().equals(template.getOwnerUserId()) && !session.isAdmin()) {
            throw new CubsException(ErrorCode.UNEXPECTED, "That layout belongs to another user.");
        }

        validate(template.getTemplateKey(), form, templateId);
        apply(template, form);

        audit.record(AuditEvent.of(ModuleCode.REPORT_TEMPLATE, AuditAction.TEMPLATE_SAVED)
                .description("Saved layout '" + template.getTemplateName() + "' for "
                        + template.getTemplateKey().label())
                .newValues("paper=" + form.paperSize() + ", columns=" + form.fieldKeys().size()));

        return template;
    }

    /** CUBS_14 A-2: stores the current layout as an additional template for that type. */
    @Transactional
    public ReportTemplate saveAsNew(ReportTemplateKey key, Form form) {
        validate(key, form, null);

        ReportTemplate template = new ReportTemplate();
        template.setTemplateKey(key);
        template.setTemplateScope(ReportTemplate.SCOPE_USER);
        template.setOwnerUserId(session.require().userId());
        template.setDefaultTemplate(false);
        template.setCreatedAt(LocalDateTime.now(clock));
        template.setCreatedBy(session.require().userId());
        apply(template, form);

        audit.record(AuditEvent.of(ModuleCode.REPORT_TEMPLATE, AuditAction.TEMPLATE_SAVED)
                .description("Created layout '" + template.getTemplateName() + "' for " + key.label())
                .newValues("paper=" + form.paperSize() + ", columns=" + form.fieldKeys().size()));

        return template;
    }

    /** CUBS_14 A-3: the layout of that type goes back to the system default. */
    @Transactional
    public void resetToSystemDefault(ReportTemplateKey key, Integer userId) {
        List<ReportTemplate> own = templates
                .findByTemplateKeyAndOwnerUserIdOrderByTemplateNameAsc(key, userId);
        if (own.isEmpty()) {
            return;
        }
        templates.deleteAll(own);

        audit.record(AuditEvent.of(ModuleCode.REPORT_TEMPLATE, AuditAction.TEMPLATE_SAVED)
                .description("Reset the layout of " + key.label() + " to the system default")
                .oldValues(own.size() + " user layout(s) removed"));
    }

    /** CUBS_14 rule: only an ADMIN may make a layout the default for every user. */
    @Transactional
    public void setAsDefault(Integer templateId) {
        ReportTemplate template = load(templateId);
        if (!session.isAdmin()) {
            throw new CubsException(ErrorCode.UNEXPECTED,
                    "Only an administrator may set the default layout.");
        }
        if (template.getOwnerUserId() != null && !template.getOwnerUserId().equals(session.require().userId())) {
            throw new CubsException(ErrorCode.UNEXPECTED, "That layout belongs to another user.");
        }

        for (ReportTemplate other : templates.findByTemplateKeyOrderByTemplateScopeAscTemplateNameAsc(
                template.getTemplateKey())) {
            if (isSameDefaultsGroup(other, template) && other.isDefaultTemplate()) {
                other.setDefaultTemplate(false);
                templates.save(other);
            }
        }
        template.setDefaultTemplate(true);
        template.setUpdatedAt(LocalDateTime.now(clock));
        template.setUpdatedBy(session.require().userId());
        templates.save(template);
    }

    private boolean isSameDefaultsGroup(ReportTemplate a, ReportTemplate b) {
        boolean bothSystem = a.isSystemScope() && b.isSystemScope();
        boolean sameOwner = a.getOwnerUserId() != null && a.getOwnerUserId().equals(b.getOwnerUserId());
        return bothSystem || sameOwner;
    }

    // ------------------------------------------------------------------ validation

    private void validate(ReportTemplateKey key, Form form, Integer editingId) {
        if (form.templateName() == null || form.templateName().isBlank()
                || form.paperSize() == null
                || form.fieldKeys() == null || form.fieldKeys().isEmpty()) {
            // E-1
            throw new CubsException(ErrorCode.TEMPLATE_INCOMPLETE);
        }

        String name = form.templateName().trim();
        // E-2, scoped to the same document or report type.
        boolean duplicate = editingId == null
                ? templates.findByTemplateKeyAndTemplateNameIgnoreCase(key, name).isPresent()
                : templates.findByTemplateKeyAndTemplateNameIgnoreCaseAndTemplateIdNot(key, name, editingId).isPresent();
        if (duplicate) {
            throw new CubsException(ErrorCode.TEMPLATE_DUPLICATE);
        }

        List<String> selected = new ArrayList<>(new LinkedHashSet<>(form.fieldKeys()));

        // "the document number, the customer name and the total amount shall remain visible".
        List<String> missing = ReportField.catalogue(key).stream()
                .filter(ReportField::required)
                .map(ReportField::key)
                .filter(required -> !selected.contains(required))
                .toList();
        if (!missing.isEmpty()) {
            throw new CubsException(ErrorCode.TEMPLATE_INCOMPLETE,
                    "The document number, the customer name and the total amount must remain visible.");
        }

        // E-3: the content must fit the chosen paper size.
        if (selected.size() > form.paperSize().maxColumns()) {
            throw new CubsException(ErrorCode.TEMPLATE_DOES_NOT_FIT);
        }
    }

    private void apply(ReportTemplate template, Form form) {
        template.setTemplateName(form.templateName().trim());
        template.setPaperSize(form.paperSize());
        template.setHeaderText(form.headerText());
        template.setFooterText(form.footerText());
        template.setUpdatedAt(LocalDateTime.now(clock));
        template.setUpdatedBy(session.require().userId());

        // Clear and flush first: report_template_column is unique on (template_id, field_key), so
        // re-adding the same key must not be issued before the old row is deleted.
        template.clearColumns();
        templates.saveAndFlush(template);

        for (String fieldKey : new LinkedHashSet<>(form.fieldKeys())) {
            ReportTemplateColumn column = new ReportTemplateColumn();
            column.setFieldKey(fieldKey);
            column.setVisible(true);
            column.setWidth(ReportField.find(template.getTemplateKey(), fieldKey).widthMm());
            template.addColumn(column);
        }

        templates.save(template);
    }
}
