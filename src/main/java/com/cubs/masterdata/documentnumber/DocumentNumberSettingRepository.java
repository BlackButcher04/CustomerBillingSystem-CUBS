package com.cubs.masterdata.documentnumber;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

public interface DocumentNumberSettingRepository extends JpaRepository<DocumentNumberSetting, Integer> {

    List<DocumentNumberSetting> findAllByOrderByDocTypeAsc();

    Optional<DocumentNumberSetting> findByDocType(DocumentType docType);

    boolean existsByDocPrefixIgnoreCase(String docPrefix);

    boolean existsByDocPrefixIgnoreCaseAndSettingIdNot(String docPrefix, Integer settingId);

    boolean existsByDocTypeAndSettingIdNot(DocumentType docType, Integer settingId);

    /**
     * Takes a write lock on the counter row.
     *
     * <p>This is what makes "two documents must never take the same number" true under
     * concurrency: the second caller blocks here until the first has committed its increment.
     * Firebird implements it as {@code SELECT ... WITH LOCK}.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from DocumentNumberSetting s where s.docType = :docType")
    Optional<DocumentNumberSetting> lockByDocType(@Param("docType") DocumentType docType);
}
