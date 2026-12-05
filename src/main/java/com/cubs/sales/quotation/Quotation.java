package com.cubs.sales.quotation;

import com.cubs.sales.document.SalesDocument;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

import java.time.LocalDate;

/** CUBS_03: a quotation adds only the two references and a validity date. */
@Entity
@Table(name = "quotation")
@DiscriminatorValue("QUOTATION")
@PrimaryKeyJoinColumn(name = "document_id")
public class Quotation extends SalesDocument {

    @Column(name = "ref_1", length = 100)
    private String ref1;

    @Column(name = "ref_2", length = 100)
    private String ref2;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    public String getRef1() {
        return ref1;
    }

    public void setRef1(String ref1) {
        this.ref1 = ref1;
    }

    public String getRef2() {
        return ref2;
    }

    public void setRef2(String ref2) {
        this.ref2 = ref2;
    }

    public LocalDate getValidUntil() {
        return validUntil;
    }

    public void setValidUntil(LocalDate validUntil) {
        this.validUntil = validUntil;
    }
}
