package com.cubs.masterdata.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * The single row that drives customer code generation (table {@code customer_code_setting}).
 *
 * <p>Like {@code company_profile}, the primary key is pinned to 1, so there is never more than
 * one setting. A format change applies only to customers added afterwards: codes already stored
 * on a customer are kept, so documents that already show them keep reading the same way.</p>
 */
@Entity
@Table(name = "customer_code_setting")
public class CustomerCodeSetting {

    @Id
    @Column(name = "setting_id")
    private Integer settingId;

    @Column(name = "code_prefix", nullable = false, length = 10)
    private String codePrefix;

    @Column(name = "code_format", nullable = false, length = 100)
    private String codeFormat;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private Integer updatedBy;

    public Integer getSettingId() {
        return settingId;
    }

    public void setSettingId(Integer settingId) {
        this.settingId = settingId;
    }

    public String getCodePrefix() {
        return codePrefix;
    }

    public void setCodePrefix(String codePrefix) {
        this.codePrefix = codePrefix;
    }

    public String getCodeFormat() {
        return codeFormat;
    }

    public void setCodeFormat(String codeFormat) {
        this.codeFormat = codeFormat;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Integer updatedBy) {
        this.updatedBy = updatedBy;
    }
}
