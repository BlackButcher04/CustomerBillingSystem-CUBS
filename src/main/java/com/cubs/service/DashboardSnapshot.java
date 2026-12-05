package com.cubs.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardSnapshot(
        long activeCustomers,
        long openQuotations,
        long cashSales,
        BigDecimal outstanding,
        long needsAttention,
        List<RecentDocument> recentDocuments
) {

    public record RecentDocument(
            String documentNumber,
            String docType,
            String customerName,
            BigDecimal totalAmount,
            String status,
            LocalDate documentDate
    ) {
    }
}
