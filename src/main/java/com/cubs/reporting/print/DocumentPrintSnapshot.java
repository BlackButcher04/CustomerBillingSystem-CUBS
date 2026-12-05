package com.cubs.reporting.print;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * A record of what was printed and how ({@code document_print_snapshot}).
 *
 * <p>CUBS_14 rule: "a document that has already been printed keeps the layout that was used when
 * it was printed, even when the template is changed afterwards". Storing the layout alongside the
 * print is what makes that true — the template may be edited or reset afterwards, and the record
 * still says what the paper looked like.</p>
 */
@Entity
@Table(name = "document_print_snapshot")
public class DocumentPrintSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "snapshot_id")
    private Integer snapshotId;

    @Column(name = "doc_type", nullable = false, length = 30)
    private String docType;

    @Column(name = "document_id")
    private Integer documentId;

    @Column(name = "payment_id")
    private Integer paymentId;

    @Column(name = "template_id")
    private Integer templateId;

    @Column(name = "template_version")
    private Integer templateVersion;

    @Column(name = "paper_size", nullable = false, length = 10)
    private String paperSize;

    @Lob
    @Column(name = "layout_snapshot")
    private String layoutSnapshot;

    @Column(name = "render_ref", length = 255)
    private String renderRef;

    @Column(name = "snapshot_hash", length = 100)
    private String snapshotHash;

    @Column(name = "printed_by", nullable = false)
    private Integer printedBy;

    @Column(name = "printed_at", nullable = false)
    private LocalDateTime printedAt;

    public Integer getSnapshotId() {
        return snapshotId;
    }

    public String getDocType() {
        return docType;
    }

    public void setDocType(String docType) {
        this.docType = docType;
    }

    public Integer getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Integer documentId) {
        this.documentId = documentId;
    }

    public Integer getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(Integer paymentId) {
        this.paymentId = paymentId;
    }

    public Integer getTemplateId() {
        return templateId;
    }

    public void setTemplateId(Integer templateId) {
        this.templateId = templateId;
    }

    public Integer getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(Integer templateVersion) {
        this.templateVersion = templateVersion;
    }

    public String getPaperSize() {
        return paperSize;
    }

    public void setPaperSize(String paperSize) {
        this.paperSize = paperSize;
    }

    public String getLayoutSnapshot() {
        return layoutSnapshot;
    }

    public void setLayoutSnapshot(String layoutSnapshot) {
        this.layoutSnapshot = layoutSnapshot;
    }

    public String getRenderRef() {
        return renderRef;
    }

    public void setRenderRef(String renderRef) {
        this.renderRef = renderRef;
    }

    public String getSnapshotHash() {
        return snapshotHash;
    }

    public void setSnapshotHash(String snapshotHash) {
        this.snapshotHash = snapshotHash;
    }

    public Integer getPrintedBy() {
        return printedBy;
    }

    public void setPrintedBy(Integer printedBy) {
        this.printedBy = printedBy;
    }

    public LocalDateTime getPrintedAt() {
        return printedAt;
    }

    public void setPrintedAt(LocalDateTime printedAt) {
        this.printedAt = printedAt;
    }
}
