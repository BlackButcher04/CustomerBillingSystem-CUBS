package com.cubs.reporting.template;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.reporting.print.DocumentPrintSnapshotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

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

    /** The engine that draws a layout: the simple trade layout, or the field-list renderer. */
    public static final String STYLE_SIMPLE = "SIMPLE";
    public static final String STYLE_FIELDS = "FIELDS";

    public record Form(String templateName, PaperSize paperSize, String headerText, String footerText,
                       List<String> fieldKeys, String groupFieldKey, String sortFieldKey,
                       boolean sortAscending, String layoutStyle) {

        /** The shape used before grouping and sorting were exposed: no group, no explicit sort. */
        public Form(String templateName, PaperSize paperSize, String headerText, String footerText,
                    List<String> fieldKeys) {
            this(templateName, paperSize, headerText, footerText, fieldKeys, null, null, true, null);
        }

        /** The shape used before the renderer style was carried on the form. */
        public Form(String templateName, PaperSize paperSize, String headerText, String footerText,
                    List<String> fieldKeys, String groupFieldKey, String sortFieldKey,
                    boolean sortAscending) {
            this(templateName, paperSize, headerText, footerText, fieldKeys,
                    groupFieldKey, sortFieldKey, sortAscending, null);
        }
    }

    /** What a layout says about order, read back from {@code report_template_setting}. */
    public record Order(String groupField, String sortField, boolean sortAscending) {
    }

    private final ReportTemplateRepository templates;
    private final ReportTemplateSettingRepository settings;
    private final DocumentPrintSnapshotRepository snapshots;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public ReportTemplateService(ReportTemplateRepository templates,
                                 ReportTemplateSettingRepository settings,
                                 DocumentPrintSnapshotRepository snapshots,
                                 AuditService audit, SessionContext session, Clock clock) {
        this.templates = templates;
        this.settings = settings;
        this.snapshots = snapshots;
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
        // The screen reads every layout in this list after the transaction has closed, not only
        // the effective one. Load their lazy columns here, or selecting any other layout from the
        // picker throws LazyInitializationException before the editor can update itself.
        for (ReportTemplate template : all) {
            template.getColumns().size();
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
        ReportTemplate template = templates
                .findFirstByTemplateKeyAndTemplateScopeAndDefaultTemplateTrue(key, ReportTemplate.SCOPE_SYSTEM)
                .orElseGet(() -> forType(key, userId).stream().findFirst()
                        .orElseThrow(() -> new CubsException(ErrorCode.TEMPLATE_INCOMPLETE,
                                "No layout exists for " + key.label() + ". Reset it to the system default.")));

        // The columns are lazy and the screen reads them after this method returns.
        template.getColumns().size();
        return template;
    }

    @Transactional(readOnly = true)
    public ReportTemplate load(Integer templateId) {
        ReportTemplate template = templates.findById(templateId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The template no longer exists."));
        // Initialise the columns here, inside the transaction: callers hold the template after it
        // is detached, and reading the layout outside a session threw LazyInitializationException
        // the moment a document was printed with a chosen format.
        template.getColumns().size();
        return template;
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

    /**
     * Removes a layout the user created. A system layout is protected and cannot be removed;
     * the rule is enforced here, not only by the screen.
     */
    @Transactional
    public void remove(Integer templateId) {
        ReportTemplate template = load(templateId);
        if (template.isSystemScope()) {
            throw new CubsException(ErrorCode.TEMPLATE_PROTECTED);
        }
        Integer userId = session.require().userId();
        if (!userId.equals(template.getOwnerUserId()) && !session.isAdmin()) {
            throw new CubsException(ErrorCode.UNEXPECTED, "That layout belongs to another user.");
        }

        // A print snapshot keeps its stored layout; only its reference to this template goes.
        snapshots.detachTemplate(templateId);
        settings.deleteByTemplateTemplateId(templateId);
        settings.flush();
        templates.delete(template);
        templates.flush();

        audit.record(AuditEvent.of(ModuleCode.REPORT_TEMPLATE, AuditAction.TEMPLATE_REMOVED)
                .description("Removed layout '" + template.getTemplateName() + "' for "
                        + template.getTemplateKey().label())
                .oldValues("paper=" + template.getPaperSize()));
    }

    /** CUBS_14 A-3: the layout of that type goes back to the system default. */
    @Transactional
    public void resetToSystemDefault(ReportTemplateKey key, Integer userId) {
        List<ReportTemplate> own = templates
                .findByTemplateKeyAndOwnerUserIdOrderByTemplateNameAsc(key, userId);
        if (own.isEmpty()) {
            return;
        }
        // The settings reference the template and are only cascaded at the database level, so
        // Hibernate would still hold them and fail on flush. Remove them first.
        for (ReportTemplate template : own) {
            snapshots.detachTemplate(template.getTemplateId());
            settings.deleteByTemplateTemplateId(template.getTemplateId());
        }
        settings.flush();
        templates.deleteAll(own);
        templates.flush();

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
        templates.saveAndFlush(template);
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

        // The renderer style is not a column of the ERD, so it lives with the order settings.
        // Carry the form's style first; older callers that do not send one keep the stored style,
        // or fall back to the historical "Simple..." name rule.
        String style = knownStyle(form.layoutStyle());
        if (style == null) {
            style = layoutStyleOf(template);
        }

        for (String fieldKey : new LinkedHashSet<>(form.fieldKeys())) {
            ReportTemplateColumn column = new ReportTemplateColumn();
            column.setFieldKey(fieldKey);
            column.setVisible(true);
            column.setWidth(ReportField.find(template.getTemplateKey(), fieldKey).widthMm());
            template.addColumn(column);
        }

        templates.saveAndFlush(template);
        saveOrder(template, form, style);
    }

    /** Stores grouping, sorting and the renderer style as key/value rows. */
    private void saveOrder(ReportTemplate template, Form form, String layoutStyle) {
        settings.deleteByTemplateTemplateId(template.getTemplateId());
        settings.flush();

        saveSetting(template, ReportTemplateSetting.SORT_FIELD, form.sortFieldKey());
        saveSetting(template, ReportTemplateSetting.SORT_DIRECTION, form.sortAscending() ? "ASC" : "DESC");
        saveSetting(template, ReportTemplateSetting.GROUP_FIELD, form.groupFieldKey());
        saveSetting(template, ReportTemplateSetting.LAYOUT_STYLE, layoutStyle);
    }

    private void saveSetting(ReportTemplate template, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        ReportTemplateSetting setting = new ReportTemplateSetting();
        setting.setTemplate(template);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        settings.save(setting);
    }

    /** The order a layout asks for, defaulting to no group and document order. */
    @Transactional(readOnly = true)
    public Order orderOf(ReportTemplate template) {
        if (template == null || template.getTemplateId() == null) {
            return new Order(null, null, true);
        }
        java.util.Map<String, String> values = settings
                .findByTemplateTemplateId(template.getTemplateId()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        ReportTemplateSetting::getSettingKey,
                        setting -> setting.getSettingValue() == null ? "" : setting.getSettingValue(),
                        (first, second) -> first));

        return new Order(
                blankToNull(values.get(ReportTemplateSetting.GROUP_FIELD)),
                blankToNull(values.get(ReportTemplateSetting.SORT_FIELD)),
                !"DESC".equalsIgnoreCase(values.get(ReportTemplateSetting.SORT_DIRECTION)));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * The renderer style of a layout. A stored style wins, so renaming a copy does not silently
     * change its engine; layouts saved before the setting existed keep the old name-prefix rule.
     */
    @Transactional(readOnly = true)
    public String layoutStyleOf(ReportTemplate template) {
        if (template == null) {
            return STYLE_FIELDS;
        }
        if (template.getTemplateId() != null) {
            String stored = knownStyle(settings.findByTemplateTemplateId(template.getTemplateId()).stream()
                    .filter(setting -> ReportTemplateSetting.LAYOUT_STYLE.equals(setting.getSettingKey()))
                    .map(ReportTemplateSetting::getSettingValue)
                    .findFirst()
                    .orElse(null));
            if (stored != null) {
                return stored;
            }
        }
        return nameStyle(template.getTemplateName());
    }

    /** True when the layout is drawn by the simple trade renderer. */
    @Transactional(readOnly = true)
    public boolean isSimpleLayout(ReportTemplate template) {
        return STYLE_SIMPLE.equals(layoutStyleOf(template));
    }

    private static String knownStyle(String style) {
        if (STYLE_SIMPLE.equalsIgnoreCase(style)) {
            return STYLE_SIMPLE;
        }
        if (STYLE_FIELDS.equalsIgnoreCase(style)) {
            return STYLE_FIELDS;
        }
        return null;
    }

    private static String nameStyle(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).startsWith("simple")
                ? STYLE_SIMPLE : STYLE_FIELDS;
    }
}
