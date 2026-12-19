package com.cubs.reporting.print;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DocumentPrintSnapshotRepository extends JpaRepository<DocumentPrintSnapshot, Integer> {

    List<DocumentPrintSnapshot> findByDocumentIdOrderByPrintedAtDesc(Integer documentId);

    List<DocumentPrintSnapshot> findByPaymentIdOrderByPrintedAtDesc(Integer paymentId);

    /** Keep the stored layout, but release the foreign key before its template is removed. */
    @Modifying
    @Query("update DocumentPrintSnapshot snapshot set snapshot.templateId = null "
            + "where snapshot.templateId = :templateId")
    int detachTemplate(@Param("templateId") Integer templateId);
}
