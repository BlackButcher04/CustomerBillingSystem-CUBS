package com.cubs.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DashboardService {

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardSnapshot load() {
        long customers = count("SELECT COUNT(*) FROM customer WHERE status = 'ACTIVE'");
        long quotations = count("SELECT COUNT(*) FROM sales_document "
                + "WHERE doc_type = 'QUOTATION' AND is_deleted = FALSE");
        long cashSales = count("SELECT COUNT(*) FROM sales_document "
                + "WHERE doc_type = 'CASH_SALE' AND is_deleted = FALSE");

        BigDecimal outstanding = jdbc.queryForObject(
                "SELECT COALESCE(SUM(cs.outstanding_amount), 0) "
                        + "FROM cash_sale cs JOIN sales_document sd ON sd.document_id = cs.document_id "
                        + "WHERE sd.is_deleted = FALSE",
                BigDecimal.class);
        if (outstanding == null) {
            outstanding = BigDecimal.ZERO;
        }

        long attention = count("SELECT COUNT(*) FROM sales_document "
                + "WHERE is_deleted = FALSE AND status IN ('PARTIALLY_TRANSFERRED', 'PARTIALLY_PAID')");

        List<DashboardSnapshot.RecentDocument> recent = jdbc.query(
                "SELECT FIRST 6 sd.document_number, sd.doc_type, c.customer_name, "
                        + "sd.total_amount, sd.status, sd.document_date "
                        + "FROM sales_document sd JOIN customer c ON c.customer_id = sd.customer_id "
                        + "WHERE sd.is_deleted = FALSE "
                        + "ORDER BY sd.created_at DESC",
                (rs, rowNum) -> new DashboardSnapshot.RecentDocument(
                        rs.getString("document_number"),
                        rs.getString("doc_type"),
                        rs.getString("customer_name"),
                        rs.getBigDecimal("total_amount"),
                        rs.getString("status"),
                        rs.getDate("document_date") == null ? null : rs.getDate("document_date").toLocalDate()));

        return new DashboardSnapshot(customers, quotations, cashSales, outstanding, attention, recent);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
