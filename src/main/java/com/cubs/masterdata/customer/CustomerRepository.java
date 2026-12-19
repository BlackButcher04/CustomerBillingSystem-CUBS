package com.cubs.masterdata.customer;

import com.cubs.core.domain.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Integer>,
        JpaSpecificationExecutor<Customer> {

    List<Customer> findAllByOrderByCustomerNameAsc();

    List<Customer> findByStatusOrderByCustomerNameAsc(RecordStatus status);

    Optional<Customer> findByCustomerNameIgnoreCase(String customerName);

    boolean existsByCustomerNameIgnoreCase(String customerName);

    boolean existsByCustomerNameIgnoreCaseAndCustomerIdNot(String customerName, Integer customerId);

    boolean existsByCustomerCodeIgnoreCase(String customerCode);

    /** Every stored code, including inactive customers, so the generator can find the next one. */
    @Query("select c.customerCode from Customer c")
    List<String> findAllCodes();
}
