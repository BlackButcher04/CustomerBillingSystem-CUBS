package com.cubs.reporting.history;

import com.cubs.masterdata.customer.Customer;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleRepository;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.payment.Payment;
import com.cubs.sales.payment.PaymentRepository;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The sales history — use case CUBS_06.
 *
 * <p>Read-only across the three document families. The three tables are queried separately and
 * merged in memory, because the specification wants one list while the schema keeps quotations,
 * cash sales and payments apart.</p>
 *
 * <p>CUBS_06 rule: "the sales history is read-only, therefore no user can modify or delete a
 * sales document from this page" — this service offers no write operation at all.</p>
 */
@Service
public class SalesHistoryService {

    /** CUBS_06 constraint: "a maximum of 5,000 records per download". */
    public static final int MAX_ROWS = 5_000;

    private final QuotationRepository quotations;
    private final CashSaleRepository cashSales;
    private final PaymentRepository payments;

    public SalesHistoryService(QuotationRepository quotations, CashSaleRepository cashSales,
                               PaymentRepository payments) {
        this.quotations = quotations;
        this.cashSales = cashSales;
        this.payments = payments;
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<SalesHistoryRow> search(SalesHistoryFilter filter) {
        SalesHistoryFilter effective = filter == null ? SalesHistoryFilter.none() : filter;
        String requestedStatus = effective.status();
        boolean hasStatus = requestedStatus != null && !requestedStatus.isBlank();
        SalesDocumentStatus documentStatus = hasStatus ? documentStatusOf(requestedStatus) : null;
        List<SalesHistoryRow> rows = new ArrayList<>();

        // A status that only payments can carry ("Bounced") matches no quotation or cash sale.
        if (!hasStatus || documentStatus != null) {
            if (includes(effective, SalesHistoryFilter.DocumentKind.QUOTATION)) {
                for (Quotation quotation : quotations.findAll(documentFilter(effective, documentStatus))) {
                    rows.add(toRow(quotation));
                }
            }
            if (includes(effective, SalesHistoryFilter.DocumentKind.CASH_SALE)) {
                for (CashSale sale : cashSales.findAll(documentFilter(effective, documentStatus))) {
                    rows.add(toRow(sale));
                }
            }
        }
        // Payment statuses live on the payment (Paid, Bounced, Draft), not in SalesDocumentStatus.
        if (includes(effective, SalesHistoryFilter.DocumentKind.PAYMENT)) {
            for (Payment payment : payments.findAll(paymentFilter(effective))) {
                if (!hasStatus || payment.statusLabel().equalsIgnoreCase(requestedStatus)) {
                    rows.add(toRow(payment));
                }
            }
        }

        rows.sort(Comparator
                .comparing(SalesHistoryRow::date, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(SalesHistoryRow::documentNumber, Comparator.reverseOrder()));

        return rows.size() > MAX_ROWS ? rows.subList(0, MAX_ROWS) : rows;
    }

    private boolean includes(SalesHistoryFilter filter, SalesHistoryFilter.DocumentKind kind) {
        return filter.documentType() == null
                || filter.documentType() == SalesHistoryFilter.DocumentKind.ALL
                || filter.documentType() == kind;
    }

    private static SalesDocumentStatus documentStatusOf(String name) {
        for (SalesDocumentStatus status : SalesDocumentStatus.values()) {
            if (status.name().equals(name)) {
                return status;
            }
        }
        return null;
    }

    /** Date range, customer and status for a sales document; generic so both kinds can use it. */
    private <T> Specification<T> documentFilter(SalesHistoryFilter filter, SalesDocumentStatus status) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.isFalse(root.get("deleted")));
            if (filter.from() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("documentDate"), filter.from()));
            }
            if (filter.to() != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("documentDate"), filter.to()));
            }
            if (filter.customerId() != null) {
                conditions.add(cb.equal(root.get("customer").get("customerId"), filter.customerId()));
            }
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private Specification<Payment> paymentFilter(SalesHistoryFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.isFalse(root.get("deleted")));
            if (filter.from() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), filter.from()));
            }
            if (filter.to() != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("paymentDate"), filter.to()));
            }
            if (filter.customerId() != null) {
                conditions.add(cb.equal(root.get("customer").get("customerId"), filter.customerId()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private SalesHistoryRow toRow(Quotation quotation) {
        return new SalesHistoryRow(
                quotation.getDocumentNumber(),
                quotation.getDocumentDate(),
                quotation.displayCustomerName(),
                text(quotation.getRef1()),
                text(quotation.getRef2()),
                "Quotation",
                description(quotation.getRef1(), quotation.getRef2()),
                quotation.getTotalAmount(),
                quotation.getStatus().label());
    }

    private SalesHistoryRow toRow(CashSale sale) {
        return new SalesHistoryRow(
                sale.getDocumentNumber(),
                sale.getDocumentDate(),
                sale.displayCustomerName(),
                text(sale.getRef1()),
                text(sale.getRef2()),
                "Cash sale",
                sale.getSourceQuotationId() == null ? "" : "From quotation #" + sale.getSourceQuotationId(),
                sale.getTotalAmount(),
                sale.getStatus().label());
    }

    private SalesHistoryRow toRow(Payment payment) {
        return new SalesHistoryRow(
                payment.getDocumentNumber(),
                payment.getPaymentDate(),
                customerName(payment.getCustomer()),
                "",
                "",
                "Payment",
                payment.getDescription(),
                payment.getAmount(),
                payment.statusLabel());
    }

    private static String customerName(Customer customer) {
        return customer == null ? "" : customer.getCustomerName();
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String description(String ref1, String ref2) {
        String first = ref1 == null ? "" : ref1;
        String second = ref2 == null ? "" : ref2;
        return second.isEmpty() ? first : (first.isEmpty() ? second : first + " / " + second);
    }

    /** Totals for a footer summary. */
    @Transactional(readOnly = true)
    public BigDecimal totalOf(List<SalesHistoryRow> rows) {
        return rows.stream()
                .map(SalesHistoryRow::total)
                .filter(total -> total != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
