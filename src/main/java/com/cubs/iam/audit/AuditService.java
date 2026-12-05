package com.cubs.iam.audit;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes audit rows.
 *
 * <p>Uses {@link Propagation#MANDATORY} semantics implicitly: it joins the caller's transaction,
 * so an audit row and the change it describes commit or roll back together. That is the point of
 * the trail — a recorded action that did not happen is worse than a missing record.</p>
 *
 * <p>CUBS_12 rule: "every login, every creation, update and deletion of a quotation, a cash sale
 * and a payment, and every change of the user, the access control, the document number, the
 * payment type and the company profile is recorded."</p>
 */
@Service
public class AuditService {

    private final AuditTrailRepository repository;
    private final SessionContext session;

    public AuditService(AuditTrailRepository repository, SessionContext session) {
        this.repository = repository;
        this.session = session;
    }

    @Transactional
    public void record(AuditEvent event) {
        AuditTrail row = new AuditTrail();
        row.setActionTimestamp(event.timestamp());
        row.setModuleCode(event.module().code());
        row.setActionType(event.action().code());
        row.setDescription(truncate(event.description()));
        row.setDocType(event.docType());
        row.setDocId(event.docId());
        row.setDocumentNumber(event.documentNumber());
        row.setOldValues(event.oldValues());
        row.setNewValues(event.newValues());

        // An explicitly supplied actor wins: failed sign-ins happen before a session exists.
        if (event.actorUsername() != null) {
            row.setActorUserId(event.actorUserId());
            row.setActorUsername(event.actorUsername());
            row.setRoleCode(event.roleCode());
        } else if (session.isAuthenticated()) {
            SignedInUser current = session.require();
            row.setActorUserId(current.userId());
            row.setActorUsername(current.username());
            row.setRoleCode(current.roleCode());
        }

        repository.save(row);
    }

    /** Convenience for the common shape: the signed-in user acted in a module. */
    @Transactional
    public void record(ModuleCode module, AuditAction action, String description) {
        record(AuditEvent.of(module, action).description(description));
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 500 ? value : value.substring(0, 497) + "...";
    }
}
