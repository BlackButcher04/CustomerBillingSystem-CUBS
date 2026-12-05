package com.cubs.iam.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AuditTrailRepository extends JpaRepository<AuditTrail, Long>,
        JpaSpecificationExecutor<AuditTrail> {

    /** Feed for "recent activity" panels. */
    List<AuditTrail> findTop20ByOrderByActionTimestampDesc();

    /** The row written most recently. Ordered by id because timestamps can tie. */
    Optional<AuditTrail> findTopByOrderByAuditIdDesc();

    long countByActionTimestampBefore(LocalDateTime cutoff);
}
