package com.cubs.masterdata.customer;

import com.cubs.core.domain.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Integer>,
        JpaSpecificationExecutor<Customer> {

    List<Customer> findAllByOrderByCustomerNameAsc();

    List<Customer> findByStatusOrderByCustomerNameAsc(RecordStatus status);

    Optional<Customer> findByCustomerNameIgnoreCase(String customerName);

    boolean existsByCustomerNameIgnoreCase(String customerName);

    boolean existsByCustomerNameIgnoreCaseAndCustomerIdNot(String customerName, Integer customerId);
}
