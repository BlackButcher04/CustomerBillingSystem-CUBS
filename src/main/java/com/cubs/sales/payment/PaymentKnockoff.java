package com.cubs.sales.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * How much of a payment was applied to one bill ({@code payment_knockoff}).
 *
 * <p>{@code remainingBalance} is what that bill owed after this payment — it is what the receipt
 * prints, so it is stored rather than recomputed.</p>
 */
@Entity
@Table(name = "payment_knockoff")
public class PaymentKnockoff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "knockoff_id")
    private Integer knockoffId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(name = "cash_sale_id", nullable = false)
    private Integer cashSaleId;

    @Column(name = "knocked_off_amount", nullable = false)
    private BigDecimal knockedOffAmount;

    @Column(name = "remaining_balance", nullable = false)
    private BigDecimal remainingBalance;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Integer getKnockoffId() {
        return knockoffId;
    }

    public Payment getPayment() {
        return payment;
    }

    public void setPayment(Payment payment) {
        this.payment = payment;
    }

    public Integer getCashSaleId() {
        return cashSaleId;
    }

    public void setCashSaleId(Integer cashSaleId) {
        this.cashSaleId = cashSaleId;
    }

    public BigDecimal getKnockedOffAmount() {
        return knockedOffAmount;
    }

    public void setKnockedOffAmount(BigDecimal knockedOffAmount) {
        this.knockedOffAmount = knockedOffAmount;
    }

    public BigDecimal getRemainingBalance() {
        return remainingBalance;
    }

    public void setRemainingBalance(BigDecimal remainingBalance) {
        this.remainingBalance = remainingBalance;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
