package com.cubs.sales.cashsale;

import com.cubs.sales.document.SalesDocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CashSaleRepository extends JpaRepository<CashSale, Integer>,
        JpaSpecificationExecutor<CashSale> {

    List<CashSale> findByDeletedFalseOrderByDocumentDateDescDocumentIdDesc();

    /**
     * Bills of a customer that still owe money, oldest first.
     *
     * <p>CUBS_05 rule: "the payment is applied to the selected bills starting with the bill that
     * has the oldest date", so the order here is part of the contract, not a convenience.</p>
     */
    @Query("""
            select c from CashSale c
            where c.customer.customerId = :customerId
              and c.deleted = false
              and c.outstandingAmount > 0
              and c.status in :statuses
            order by c.documentDate asc, c.documentId asc
            """)
    List<CashSale> findOutstandingForCustomer(@Param("customerId") Integer customerId,
                                              @Param("statuses") List<SalesDocumentStatus> statuses);
}
