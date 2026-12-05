package com.cubs.reporting.print;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentPrintSnapshotRepository extends JpaRepository<DocumentPrintSnapshot, Integer> {

    List<DocumentPrintSnapshot> findByDocumentIdOrderByPrintedAtDesc(Integer documentId);

    List<DocumentPrintSnapshot> findByPaymentIdOrderByPrintedAtDesc(Integer paymentId);
}
