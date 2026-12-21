package com.cubs.reporting.template;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A named setting on a layout (CUBS_14 step 7: grouping, sorting and the default filter).
 *
 * <p>The ERD gives no column for sort direction, so the three settings that decide order live
 * here rather than in a new table: {@code sortField}, {@code sortDirection} and
 * {@code groupField}. The renderer style ({@code layoutStyle}) is also kept here, so a saved
 * copy of a simple trade layout keeps its renderer when it is renamed.
 * {@code report_template_grouping} stays unused for now, which is recorded in the deviations
 * document.</p>
 */
@Entity
@Table(name = "report_template_setting")
public class ReportTemplateSetting {

    public static final String SORT_FIELD = "sortField";
    public static final String SORT_DIRECTION = "sortDirection";
    public static final String GROUP_FIELD = "groupField";
    public static final String LAYOUT_STYLE = "layoutStyle";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "setting_id")
    private Integer settingId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private ReportTemplate template;

    @Column(name = "setting_key", nullable = false, length = 50)
    private String settingKey;

    @Column(name = "setting_value", length = 500)
    private String settingValue;

    public Integer getSettingId() {
        return settingId;
    }

    public ReportTemplate getTemplate() {
        return template;
    }

    public void setTemplate(ReportTemplate template) {
        this.template = template;
    }

    public String getSettingKey() {
        return settingKey;
    }

    public void setSettingKey(String settingKey) {
        this.settingKey = settingKey;
    }

    public String getSettingValue() {
        return settingValue;
    }

    public void setSettingValue(String settingValue) {
        this.settingValue = settingValue;
    }
}
