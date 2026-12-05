package com.cubs.sales.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentKnockoffRepository extends JpaRepository<PaymentKnockoff, Integer> {

    List<PaymentKnockoff> findByPaymentPaymentIdOrderByKnockoffIdAsc(Integer paymentId);

    List<PaymentKnockoff> findByCashSaleId(Integer cashSaleId);

    boolean existsByCashSaleId(Integer cashSaleId);

    void deleteByPaymentPaymentId(Integer paymentId);
}
