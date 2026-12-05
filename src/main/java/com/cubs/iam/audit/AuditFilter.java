package com.cubs.iam.audit;

import com.cubs.core.security.ModuleCode;

import java.time.LocalDate;

/**
 * What the audit-trail filter bar submits (CUBS_12 step 4: "by user, date range, module or
 * action type").
 *
 * @param username free text, matched against the recorded username
 * @param module   null means every module
 * @param action   null means every action
 * @param from     inclusive start date, or null
 * @param to       inclusive end date, or null
 */
public record AuditFilter(String username, ModuleCode module, AuditAction action,
                          LocalDate from, LocalDate to) {

    public static AuditFilter none() {
        return new AuditFilter(null, null, null, null, null);
    }

    public boolean isEmpty() {
        return (username == null || username.isBlank())
                && module == null && action == null && from == null && to == null;
    }

    public AuditFilter withUsername(String value) {
        return new AuditFilter(value, module, action, from, to);
    }

    public AuditFilter withModule(ModuleCode value) {
        return new AuditFilter(username, value, action, from, to);
    }

    public AuditFilter withAction(AuditAction value) {
        return new AuditFilter(username, module, value, from, to);
    }

    public AuditFilter withDates(LocalDate start, LocalDate end) {
        return new AuditFilter(username, module, action, start, end);
    }
}
