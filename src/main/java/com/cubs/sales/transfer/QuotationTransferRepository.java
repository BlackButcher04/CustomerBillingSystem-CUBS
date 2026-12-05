package com.cubs.sales.transfer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuotationTransferRepository extends JpaRepository<QuotationTransfer, Integer> {

    List<QuotationTransfer> findByQuotationIdOrderByTransferIdAsc(Integer quotationId);
}
