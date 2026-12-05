package com.cubs.iam.audit;

import com.cubs.core.security.ModuleCode;

import java.time.LocalDateTime;

/**
 * One thing worth recording, described before it is stored.
 *
 * <p>A fluent object rather than a record: most events set only three fields, and an
 * eleven-argument constructor at every call site would be unreadable.</p>
 */
public final class AuditEvent {

    private final ModuleCode module;
    private final AuditAction action;

    private String description;
    private Integer actorUserId;
    private String actorUsername;
    private String roleCode;
    private String docType;
    private Integer docId;
    private String documentNumber;
    private String oldValues;
    private String newValues;
    private LocalDateTime timestamp = LocalDateTime.now();

    private AuditEvent(ModuleCode module, AuditAction action) {
        this.module = module;
        this.action = action;
    }

    public static AuditEvent of(ModuleCode module, AuditAction action) {
        return new AuditEvent(module, action);
    }

    public AuditEvent description(String value) {
        this.description = value;
        return this;
    }

    /** Use for events recorded before a session exists, such as a failed sign-in. */
    public AuditEvent actor(Integer userId, String username, String role) {
        this.actorUserId = userId;
        this.actorUsername = username;
        this.roleCode = role;
        return this;
    }

    public AuditEvent document(String docType, Integer docId, String documentNumber) {
        this.docType = docType;
        this.docId = docId;
        this.documentNumber = documentNumber;
        return this;
    }

    public AuditEvent oldValues(String value) {
        this.oldValues = value;
        return this;
    }

    public AuditEvent newValues(String value) {
        this.newValues = value;
        return this;
    }

    public ModuleCode module() {
        return module;
    }

    public AuditAction action() {
        return action;
    }

    public String description() {
        return description;
    }

    public Integer actorUserId() {
        return actorUserId;
    }

    public String actorUsername() {
        return actorUsername;
    }

    public String roleCode() {
        return roleCode;
    }

    public String docType() {
        return docType;
    }

    public Integer docId() {
        return docId;
    }

    public String documentNumber() {
        return documentNumber;
    }

    public String oldValues() {
        return oldValues;
    }

    public String newValues() {
        return newValues;
    }

    public LocalDateTime timestamp() {
        return timestamp;
    }
}
