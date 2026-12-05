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
 * The default rights of a role in one module ({@code role_access_control}, seeded by V2).
 *
 * <p>This is the baseline CUBS_11 edits. A user's own overrides can only narrow it — see
 * {@link AccessRight#intersect(AccessRight)}.</p>
 */
@Entity
@Table(name = "role_access_control")
public class RoleAccessControl {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "access_id")
    private Integer accessId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_code", nullable = false, length = 10)
    private Role role;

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

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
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
}
