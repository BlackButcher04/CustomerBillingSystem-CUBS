package com.cubs.masterdata.documentnumber;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The running counter for one document type in one period (CUBS_09, V14).
 *
 * <p>Before V14 a document type had a single counter that was overwritten when its period
 * rolled over, so the previous period's last number was lost and nothing on screen could say
 * which number sets had been used. One row per period fixes both: the next number for a period
 * survives its end, and the administrator can set it.</p>
 *
 * <p>{@code periodStart} is the first day of the period — the 1st of the month for a
 * {@code MONTHLY} setting, 1 January for a {@code YEARLY} one. A date rather than a year/month
 * pair so that {@code uq_counter_period} is actually enforced: Firebird lets NULLs repeat, so a
 * nullable month column would allow two yearly counters side by side.</p>
 */
@Entity
@Table(name = "document_number_counter")
public class DocumentNumberCounter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "counter_id")
    private Integer counterId;

    /**
     * The owning setting, carried as an id rather than an association: the counter is always read
     * beside its setting, and an id cannot throw {@code LazyInitializationException} after the
     * transaction that loaded it has closed.
     */
    @Column(name = "setting_id", nullable = false)
    private Integer settingId;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    /** The number this period will issue next. One-based, so a fresh period starts at 1. */
    @Column(name = "next_number", nullable = false)
    private int nextNumber = 1;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private Integer updatedBy;

    protected DocumentNumberCounter() {
    }

    public DocumentNumberCounter(Integer settingId, LocalDate periodStart, int nextNumber) {
        this.settingId = settingId;
        this.periodStart = periodStart;
        this.nextNumber = nextNumber;
    }

    public Integer getCounterId() {
        return counterId;
    }

    public Integer getSettingId() {
        return settingId;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public int getNextNumber() {
        return nextNumber;
    }

    public void setNextNumber(int nextNumber) {
        this.nextNumber = nextNumber;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Integer updatedBy) {
        this.updatedBy = updatedBy;
    }
}
