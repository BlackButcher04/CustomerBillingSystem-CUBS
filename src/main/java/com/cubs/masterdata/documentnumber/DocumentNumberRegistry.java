package com.cubs.masterdata.documentnumber;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * The global register of issued document numbers.
 *
 * <p>Its {@code UNIQUE (document_number)} constraint is the real guarantee behind CUBS_03/04/05
 * rule "the document number of every document must be unique": even if two processes raced, the
 * second insert fails rather than issuing a duplicate.</p>
 */
@Entity
@Table(name = "document_number_registry")
public class DocumentNumberRegistry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "registry_id")
    private Long registryId;

    @Column(name = "document_number", nullable = false, length = 50)
    private String documentNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 20)
    private DocumentType docType;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected DocumentNumberRegistry() {
    }

    public DocumentNumberRegistry(String documentNumber, DocumentType docType, LocalDateTime createdAt) {
        this.documentNumber = documentNumber;
        this.docType = docType;
        this.createdAt = createdAt;
    }

    public Long getRegistryId() {
        return registryId;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public DocumentType getDocType() {
        return docType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
