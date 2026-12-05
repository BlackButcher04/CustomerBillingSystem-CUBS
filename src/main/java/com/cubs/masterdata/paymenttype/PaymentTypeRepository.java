package com.cubs.masterdata.paymenttype;

import com.cubs.core.domain.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentTypeRepository extends JpaRepository<PaymentType, Integer> {

    List<PaymentType> findAllByOrderByCodeAsc();

    List<PaymentType> findByStatusOrderByCodeAsc(RecordStatus status);

    Optional<PaymentType> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndPaymentTypeIdNot(String code, Integer paymentTypeId);
}
