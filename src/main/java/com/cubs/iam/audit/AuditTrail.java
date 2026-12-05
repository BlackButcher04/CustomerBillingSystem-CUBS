package com.cubs.iam.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * One recorded action ({@code audit_trail}, migration V1 section A).
 *
 * <p>{@code module_code} and {@code action_type} are deliberately plain strings rather than
 * enums: the table must be able to display any historical value, including one written by an
 * older build, without the query failing. {@link ModuleCodeLabel} resolves the known ones for
 * display.</p>
 *
 * <p>The table is append-only. CUBS_12 rule: "the audit trail is read-only, therefore no user
 * can modify or delete a recorded action."</p>
 */
@Entity
@Table(name = "audit_trail")
public class AuditTrail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    private Long auditId;

    @Column(name = "action_timestamp", nullable = false)
    private LocalDateTime actionTimestamp;

    @Column(name = "actor_user_id")
    private Integer actorUserId;

    @Column(name = "actor_username", length = 50)
    private String actorUsername;

    @Column(name = "role_code", length = 10)
    private String roleCode;

    @Column(name = "module_code", nullable = false, length = 40)
    private String moduleCode;

    @Column(name = "action_type", nullable = false, length = 30)
    private String actionType;

    @Column(name = "doc_type", length = 30)
    private String docType;

    @Column(name = "doc_id")
    private Integer docId;

    @Column(name = "document_number", length = 50)
    private String documentNumber;

    @Column(name = "description", length = 500)
    private String description;

    @Lob
    @Column(name = "old_values")
    private String oldValues;

    @Lob
    @Column(name = "new_values")
    private String newValues;

    public Long getAuditId() {
        return auditId;
    }

    public LocalDateTime getActionTimestamp() {
        return actionTimestamp;
    }

    public void setActionTimestamp(LocalDateTime actionTimestamp) {
        this.actionTimestamp = actionTimestamp;
    }

    public Integer getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(Integer actorUserId) {
        this.actorUserId = actorUserId;
    }

    public String getActorUsername() {
        return actorUsername;
    }

    public void setActorUsername(String actorUsername) {
        this.actorUsername = actorUsername;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getModuleCode() {
        return moduleCode;
    }

    public void setModuleCode(String moduleCode) {
        this.moduleCode = moduleCode;
    }

    public String getActionType() {
        return actionType;
    }

    public void setActionType(String actionType) {
        this.actionType = actionType;
    }

    public String getDocType() {
        return docType;
    }

    public void setDocType(String docType) {
        this.docType = docType;
    }

    public Integer getDocId() {
        return docId;
    }

    public void setDocId(Integer docId) {
        this.docId = docId;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public void setDocumentNumber(String documentNumber) {
        this.documentNumber = documentNumber;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getOldValues() {
        return oldValues;
    }

    public void setOldValues(String oldValues) {
        this.oldValues = oldValues;
    }

    public String getNewValues() {
        return newValues;
    }

    public void setNewValues(String newValues) {
        this.newValues = newValues;
    }
}
