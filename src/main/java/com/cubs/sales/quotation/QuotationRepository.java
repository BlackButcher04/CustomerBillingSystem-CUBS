package com.cubs.sales.quotation;

import com.cubs.sales.document.SalesDocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface QuotationRepository extends JpaRepository<Quotation, Integer>,
        JpaSpecificationExecutor<Quotation> {

    List<Quotation> findByDeletedFalseOrderByDocumentDateDescDocumentIdDesc();

    List<Quotation> findByStatusInAndDeletedFalseOrderByDocumentDateAsc(List<SalesDocumentStatus> statuses);
}
