package com.cubs.sales.transfer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuotationTransferRepository extends JpaRepository<QuotationTransfer, Integer> {

    java.util.List<QuotationTransfer> findByQuotationIdOrderByCreatedAtDesc(Integer quotationId);

    java.util.Optional<QuotationTransfer> findFirstByCashSaleIdOrderByCreatedAtDesc(Integer cashSaleId);

    List<QuotationTransfer> findByQuotationIdOrderByTransferIdAsc(Integer quotationId);
}
