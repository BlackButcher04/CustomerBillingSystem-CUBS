package com.cubs.reporting.template;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A print/report layout (CUBS_14, table {@code report_template}).
 *
 * <p>{@code templateScope} is SYSTEM for the layouts seeded by V2 and USER for the ones a user
 * saves. CUBS_14 rule: "a template that is saved by a USER applies only to that user, while a
 * template that is saved by the ADMIN may be set as the default template for all users".</p>
 */
@Entity
@Table(name = "report_template")
public class ReportTemplate {

    public static final String SCOPE_SYSTEM = "SYSTEM";
    public static final String SCOPE_USER = "USER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "template_id")
    private Integer templateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_key", nullable = false, length = 30)
    private ReportTemplateKey templateKey;

    @Column(name = "template_name", nullable = false, length = 100)
    private String templateName;

    @Column(name = "template_scope", nullable = false, length = 10)
    private String templateScope = SCOPE_SYSTEM;

    @Enumerated(EnumType.STRING)
    @Column(name = "paper_size", nullable = false, length = 10)
    private PaperSize paperSize = PaperSize.A4;

    @Column(name = "is_default", nullable = false)
    private boolean defaultTemplate;

    @Column(name = "owner_user_id")
    private Integer ownerUserId;

    @Column(name = "header_text", length = 1000)
    private String headerText;

    @Column(name = "footer_text", length = 1000)
    private String footerText;

    @Column(name = "created_by")
    private Integer createdBy;

    @Column(name = "updated_by")
    private Integer updatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<ReportTemplateColumn> columns = new ArrayList<>();

    /** The field keys this layout prints, in order. */
    public List<String> visibleFieldKeys() {
        List<String> keys = new ArrayList<>();
        for (ReportTemplateColumn column : columns) {
            if (column.isVisible()) {
                keys.add(column.getFieldKey());
            }
        }
        return keys;
    }

    public void addColumn(ReportTemplateColumn column) {
        column.setTemplate(this);
        column.setDisplayOrder(columns.size());
        columns.add(column);
    }

    public boolean isSystemScope() {
        return SCOPE_SYSTEM.equals(templateScope);
    }

    public Integer getTemplateId() {
        return templateId;
    }

    public ReportTemplateKey getTemplateKey() {
        return templateKey;
    }

    public void setTemplateKey(ReportTemplateKey templateKey) {
        this.templateKey = templateKey;
    }

    public String getTemplateName() {
        return templateName;
    }

    public void setTemplateName(String templateName) {
        this.templateName = templateName;
    }

    public String getTemplateScope() {
        return templateScope;
    }

    public void setTemplateScope(String templateScope) {
        this.templateScope = templateScope;
    }

    public PaperSize getPaperSize() {
        return paperSize;
    }

    public void setPaperSize(PaperSize paperSize) {
        this.paperSize = paperSize;
    }

    public boolean isDefaultTemplate() {
        return defaultTemplate;
    }

    public void setDefaultTemplate(boolean defaultTemplate) {
        this.defaultTemplate = defaultTemplate;
    }

    public Integer getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(Integer ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public String getHeaderText() {
        return headerText;
    }

    public void setHeaderText(String headerText) {
        this.headerText = headerText;
    }

    public String getFooterText() {
        return footerText;
    }

    public void setFooterText(String footerText) {
        this.footerText = footerText;
    }

    public Integer getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Integer createdBy) {
        this.createdBy = createdBy;
    }

    public Integer getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Integer updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<ReportTemplateColumn> getColumns() {
        return columns;
    }

    public void clearColumns() {
        columns.clear();
    }
}
