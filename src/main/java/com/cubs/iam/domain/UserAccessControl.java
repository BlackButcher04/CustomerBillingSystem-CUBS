package com.cubs.iam.domain;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * A per-user override for one module ({@code user_access_control}).
 *
 * <p>An empty set of rows for a user means "inherit the role". Once a row exists for a module,
 * that row is intersected with the role right, so an override can reduce access but never
 * grant more than the role allows (CUBS_11 rule).</p>
 */
@Entity
@Table(name = "user_access_control")
public class UserAccessControl {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "access_id")
    private Integer accessId;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "module_code", nullable = false, length = 40)
    private ModuleCode module;

    @Column(name = "can_view", nullable = false)
    private boolean canView;

    @Column(name = "can_add", nullable = false)
    private boolean canAdd;

    @Column(name = "can_edit", nullable = false)
    private boolean canEdit;

    @Column(name = "can_delete", nullable = false)
    private boolean canDelete;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private Integer updatedBy;

    public AccessRight toRight() {
        return AccessRight.of(canView, canAdd, canEdit, canDelete);
    }

    public void apply(AccessRight right) {
        this.canView = right.canView();
        this.canAdd = right.canAdd();
        this.canEdit = right.canEdit();
        this.canDelete = right.canDelete();
    }

    public Integer getAccessId() {
        return accessId;
    }

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public ModuleCode getModule() {
        return module;
    }

    public void setModule(ModuleCode module) {
        this.module = module;
    }

    public boolean isCanView() {
        return canView;
    }

    public boolean isCanAdd() {
        return canAdd;
    }

    public boolean isCanEdit() {
        return canEdit;
    }

    public boolean isCanDelete() {
        return canDelete;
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

    public Integer getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Integer updatedBy) {
        this.updatedBy = updatedBy;
    }
}
