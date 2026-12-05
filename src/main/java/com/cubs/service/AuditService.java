package com.cubs.service;

import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.AuditTrail;
import com.cubs.domain.security.ModuleCode;
import com.cubs.repository.AuditTrailRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_DESCRIPTION = 500;

    private final AuditTrailRepository auditTrail;

    public AuditService(AuditTrailRepository auditTrail) {
        this.auditTrail = auditTrail;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AppUser actor, String actorUsername, ModuleCode module,
                       String actionType, String description) {
        try {
            AuditTrail entry = new AuditTrail();
            entry.setActionTimestamp(LocalDateTime.now());
            if (actor != null) {
                entry.setActorUserId(actor.getUserId());
                entry.setActorUsername(actor.getUsername());
                entry.setRoleCode(actor.getRole().name());
            } else {
                entry.setActorUsername(actorUsername);
            }
            entry.setModuleCode(module);
            entry.setActionType(actionType);
            entry.setDescription(truncate(description));
            auditTrail.save(entry);
        } catch (Exception ex) {
            // Auditing must never take the application down; the failure is
            // still visible in the application log.
            log.error("Could not write audit entry {} / {}", module, actionType, ex);
        }
    }

    public void loginSuccess(AppUser user) {
        record(user, user.getUsername(), ModuleCode.SECURITY, "LOGIN_SUCCESS",
                "User '" + user.getUsername() + "' signed in as " + user.getRole());
    }

    public void loginFailure(String username, String reason) {
        record(null, username, ModuleCode.SECURITY, "LOGIN_FAILED",
                "Sign-in failed for '" + username + "': " + reason);
    }

    public void logout(AppUser user) {
        record(user, user.getUsername(), ModuleCode.SECURITY, "LOGOUT",
                "User '" + user.getUsername() + "' signed out");
    }

    public void passwordChanged(AppUser user) {
        record(user, user.getUsername(), ModuleCode.SECURITY, "PASSWORD_CHANGE",
                "User '" + user.getUsername() + "' changed their password");
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_DESCRIPTION) {
            return value;
        }
        return value.substring(0, MAX_DESCRIPTION - 3) + "...";
    }
}
