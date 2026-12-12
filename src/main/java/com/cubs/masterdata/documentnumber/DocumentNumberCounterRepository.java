package com.cubs.masterdata.documentnumber;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The per-period counters of a document-number setting (V14).
 *
 * <p>No lock is declared here on purpose. Concurrency is serialised by the setting row, which
 * {@link DocumentNumberSettingRepository#lockByDocType} already write-locks for the whole issue;
 * adding a second locking path would be a second way to get it wrong.</p>
 */
public interface DocumentNumberCounterRepository extends JpaRepository<DocumentNumberCounter, Integer> {

    /** Newest period first — the order the number-set grid shows. */
    List<DocumentNumberCounter> findBySettingIdOrderByPeriodStartDesc(Integer settingId);

    Optional<DocumentNumberCounter> findBySettingIdAndPeriodStart(Integer settingId, LocalDate periodStart);

    boolean existsBySettingIdAndPeriodStart(Integer settingId, LocalDate periodStart);

    boolean existsBySettingIdAndPeriodStartAndCounterIdNot(Integer settingId, LocalDate periodStart,
                                                           Integer counterId);
}
