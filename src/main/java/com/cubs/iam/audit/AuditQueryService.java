package com.cubs.iam.audit;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the audit trail — use case CUBS_12.
 *
 * <p>Read-only by construction: this service offers no way to change or delete a recorded
 * action, which is what CUBS_12's rule requires ("the audit trail is read-only, therefore no
 * user can modify or delete a recorded action").</p>
 *
 * <p>Retention: the specification keeps twelve months. {@link #expiredBefore(int)} exists so the
 * purge can be a scheduled job later; nothing deletes rows automatically yet, because silently
 * destroying audit data is a decision the owner should make explicitly.</p>
 */
@Service
public class AuditQueryService {

    private static final int RETENTION_MONTHS = 12;

    private final AuditTrailRepository repository;

    public AuditQueryService(AuditTrailRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<AuditTrail> search(AuditFilter filter) {
        return repository.findAll(specification(filter),
                Sort.by(Sort.Direction.DESC, "actionTimestamp")
                        .and(Sort.by(Sort.Direction.DESC, "auditId")));
    }

    @Transactional(readOnly = true)
    public long count(AuditFilter filter) {
        return repository.count(specification(filter));
    }

    /** Feed for the dashboard's "recent activity" panel. */
    @Transactional(readOnly = true)
    public List<AuditTrail> recent() {
        return repository.findTop20ByOrderByActionTimestampDesc();
    }

    /** Rows older than the retention window. Nothing calls this yet — see the class note. */
    @Transactional(readOnly = true)
    public long expiredBefore(LocalDateTime now) {
        return repository.countByActionTimestampBefore(now.minusMonths(RETENTION_MONTHS));
    }

    private Specification<AuditTrail> specification(AuditFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (filter == null) {
                return cb.conjunction();
            }
            if (filter.username() != null && !filter.username().isBlank()) {
                String pattern = "%" + filter.username().trim().toLowerCase() + "%";
                conditions.add(cb.like(cb.lower(root.get("actorUsername")), pattern));
            }
            if (filter.module() != null) {
                conditions.add(cb.equal(root.get("moduleCode"), filter.module().code()));
            }
            if (filter.action() != null) {
                conditions.add(cb.equal(root.get("actionType"), filter.action().code()));
            }
            if (filter.from() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("actionTimestamp"),
                        filter.from().atStartOfDay()));
            }
            if (filter.to() != null) {
                // Inclusive end date: everything up to the start of the following day.
                conditions.add(cb.lessThan(root.get("actionTimestamp"),
                        filter.to().plusDays(1).atStartOfDay()));
            }
            return conditions.isEmpty()
                    ? cb.conjunction()
                    : cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
