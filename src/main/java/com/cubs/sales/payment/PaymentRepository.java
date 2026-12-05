package com.cubs.sales.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Integer>,
        JpaSpecificationExecutor<Payment> {

    List<Payment> findByDeletedFalseOrderByPaymentDateDescPaymentIdDesc();
}
