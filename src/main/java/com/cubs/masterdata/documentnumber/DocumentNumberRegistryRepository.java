package com.cubs.masterdata.documentnumber;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentNumberRegistryRepository extends JpaRepository<DocumentNumberRegistry, Long> {

    boolean existsByDocumentNumber(String documentNumber);

    long countByDocType(DocumentType docType);
}
