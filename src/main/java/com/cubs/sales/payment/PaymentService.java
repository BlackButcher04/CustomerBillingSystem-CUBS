package com.cubs.sales.payment;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.NumberGenerator;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeRepository;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleRepository;
import com.cubs.sales.document.SalesDocumentStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Knockoff payments — use case CUBS_05.
 *
 * <p>The user selects one or more bills and enters a single amount; the system decides how much
 * goes to each bill, oldest first (CUBS_05 rule: "the payment is applied to the selected bills
 * starting with the bill that has the oldest date").</p>
 *
 * <p>CUBS_05 E-3 forbids paying more than the selected bills owe, so
 * {@code unapplied_amount} is always zero and a surplus is refused rather than carried.</p>
 */
@Service
public class PaymentService {

    /** CUBS_05 constraint: a payment knocks off at least one and at most fifty bills. */
    public static final int MAX_BILLS = 50;

    public record Form(Integer customerId, Integer paymentTypeId, LocalDate paymentDate,
                       BigDecimal amount, String description, String remarks, String chequeNumber) {
    }

    private final PaymentRepository payments;
    private final PaymentKnockoffRepository knockoffs;
    private final CashSaleRepository cashSales;
    private final CustomerRepository customers;
    private final PaymentTypeRepository paymentTypes;
    private final NumberGenerator numbers;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, PaymentKnockoffRepository knockoffs,
                          CashSaleRepository cashSales, CustomerRepository customers,
                          PaymentTypeRepository paymentTypes, NumberGenerator numbers,
                          AuditService audit, SessionContext session, Clock clock) {
        this.payments = payments;
        this.knockoffs = knockoffs;
        this.cashSales = cashSales;
        this.customers = customers;
        this.paymentTypes = paymentTypes;
        this.numbers = numbers;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Payment> search(String text, LocalDate from, LocalDate to) {
        Specification<Payment> filter = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.isFalse(root.get("deleted")));
            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.trim().toLowerCase() + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(root.get("documentNumber")), pattern),
                        cb.like(cb.lower(root.get("customer").get("customerName")), pattern)));
            }
            if (from != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), from));
            }
            if (to != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("paymentDate"), to));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        return payments.findAll(filter,
                Sort.by(Sort.Direction.DESC, "paymentDate").and(Sort.by(Sort.Direction.DESC, "paymentId")));
    }

    @Transactional(readOnly = true)
    public Payment load(Integer paymentId) {
        return payments.findById(paymentId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The payment no longer exists."));
    }

    @Transactional(readOnly = true)
    public List<PaymentKnockoff> knockoffsOf(Integer paymentId) {
        return knockoffs.findByPaymentPaymentIdOrderByKnockoffIdAsc(paymentId);
    }

    @Transactional
    public Payment create(Form form, List<Integer> cashSaleIds) {
        return create(form, cashSaleIds, null);
    }

    /**
     * Creates a payment that carries a number already issued to another document.
     *
     * <p>Used by the dialog that opens when a cash sale is saved: the payment takes the bill's own
     * number, so the bill, its payment and the printed receipt can be matched by one number. The
     * number is deliberately <em>not</em> re-registered — {@code document_number_registry} already
     * holds it, and its unique constraint is what stops any number being issued twice.</p>
     */
    @Transactional
    public Payment create(Form form, List<Integer> cashSaleIds, String reusedNumber) {
        validateForm(form);
        List<CashSale> bills = requireBills(form.customerId(), cashSaleIds, form.amount());

        String number = numberFor(reusedNumber);
        Payment payment = new Payment();
        payment.setDocumentNumber(number);
        payment.setCustomer(requireCustomer(form.customerId()));
        payment.setPaymentType(requirePaymentType(form.paymentTypeId()));
        payment.setPaymentDate(form.paymentDate() == null ? LocalDate.now(clock) : form.paymentDate());
        payment.setDescription(blankToDefault(form.description(), "Payments"));
        payment.setRemarks(trimToNull(form.remarks()));
        payment.setChequeNumber(trimToNull(form.chequeNumber()));
        payment.setAmount(scale(form.amount()));
        payment.setUnappliedAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        payment.setFinalized(true);
        payment.setCreatedBy(session.require().userId());
        payment.setCreatedAt(LocalDateTime.now(clock));
        payments.save(payment);

        apply(payment, bills, form.amount());

        audit.record(AuditEvent.of(ModuleCode.PAYMENT, AuditAction.DOCUMENT_CREATED)
                .description("Knocked off " + bills.size() + " bill(s) for "
                        + payment.getCustomer().getCustomerName() + " with payment " + number)
                .document(DocumentType.PAYMENT.name(), payment.getPaymentId(), number)
                .newValues("amount=" + payment.getAmount() + ", type=" + payment.getPaymentType().getCode()));

        return payment;
    }

    /**
     * CUBS_05 A-1: changing a payment recalculates the affected bills.
     *
     * <p>Implemented as a full reversal followed by a fresh allocation, which is the only way to
     * keep the bills' outstanding amounts correct when the selection or the amount changes.</p>
     */
    @Transactional
    public Payment update(Integer paymentId, Form form, List<Integer> cashSaleIds) {
        Payment payment = load(paymentId);
        validateForm(form);
        List<CashSale> bills = requireBills(form.customerId(), cashSaleIds, form.amount());

        String before = "amount=" + payment.getAmount() + ", description=" + payment.getDescription();
        reverse(payment);

        payment.setCustomer(requireCustomer(form.customerId()));
        payment.setPaymentType(requirePaymentType(form.paymentTypeId()));
        if (form.paymentDate() != null) {
            payment.setPaymentDate(form.paymentDate());
        }
        payment.setDescription(blankToDefault(form.description(), "Payments"));
        payment.setRemarks(trimToNull(form.remarks()));
        payment.setChequeNumber(trimToNull(form.chequeNumber()));
        payment.setAmount(scale(form.amount()));
        payment.setUpdatedAt(LocalDateTime.now(clock));
        payments.save(payment);

        apply(payment, bills, form.amount());

        audit.record(AuditEvent.of(ModuleCode.PAYMENT, AuditAction.DOCUMENT_UPDATED)
                .description("Updated payment " + payment.getDocumentNumber())
                .document(DocumentType.PAYMENT.name(), paymentId, payment.getDocumentNumber())
                .oldValues(before)
                .newValues("amount=" + payment.getAmount()));

        return payment;
    }

    /** CUBS_05 A-2: deleting a payment reverses what it applied. */
    @Transactional
    public void delete(Integer paymentId) {
        Payment payment = load(paymentId);
        reverse(payment);

        payment.setDeleted(true);
        payment.setUpdatedAt(LocalDateTime.now(clock));
        payments.save(payment);

        audit.record(AuditEvent.of(ModuleCode.PAYMENT, AuditAction.DOCUMENT_DELETED)
                .description("Deleted payment " + payment.getDocumentNumber() + " and reversed its knockoffs")
                .document(DocumentType.PAYMENT.name(), paymentId, payment.getDocumentNumber())
                .oldValues("is_deleted=false")
                .newValues("is_deleted=true"));
    }

    /**
     * Marks a cheque payment as bounced and puts the bills it knocked off back into arrears.
     *
     * <p>The money never arrived, so the allocation is reversed exactly as a delete reverses it —
     * the bills return to {@code CASH_SALES} with their outstanding restored, and a new payment is
     * recorded when the cheque clears. There is deliberately no un-bounce: re-applying the old
     * payment after a re-payment would count the same money twice.</p>
     */
    @Transactional
    public Payment bounce(Integer paymentId, LocalDate bouncedOn) {
        Payment payment = load(paymentId);
        if (payment.isDeleted()) {
            throw new CubsException(ErrorCode.PAYMENT_IN_USE,
                    "A deleted payment cannot be marked as bounced.");
        }
        if (payment.isBounced()) {
            throw new CubsException(ErrorCode.PAYMENT_IN_USE,
                    "This payment is already marked as a bounced cheque.");
        }

        LocalDate on = bouncedOn == null ? LocalDate.now(clock) : bouncedOn;

        // The same reversal a delete performs: the bills owe the money again.
        reverse(payment);

        payment.setBounced(true);
        payment.setBouncedOn(on);
        payment.setUpdatedAt(LocalDateTime.now(clock));
        payments.save(payment);

        audit.record(AuditEvent.of(ModuleCode.PAYMENT, AuditAction.DOCUMENT_UPDATED)
                .description("Cheque " + blankToDefault(payment.getChequeNumber(), payment.getDocumentNumber())
                        + " bounced on " + on + "; the bills it paid are outstanding again")
                .document(DocumentType.PAYMENT.name(), paymentId, payment.getDocumentNumber())
                .oldValues("is_bounced=false")
                .newValues("is_bounced=true, bounced_on=" + on));

        return payment;
    }

    // ------------------------------------------------------------------ allocation

    /**
     * Applies {@code amount} across the bills, oldest first, and updates every bill's status.
     */
    private void apply(Payment payment, List<CashSale> bills, BigDecimal amount) {
        BigDecimal remaining = scale(amount);
        LocalDateTime now = LocalDateTime.now(clock);

        for (CashSale bill : bills) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal outstanding = scale(bill.getOutstandingAmount());
            BigDecimal applied = remaining.min(outstanding);
            if (applied.signum() <= 0) {
                continue;
            }

            BigDecimal leftOver = outstanding.subtract(applied).setScale(2, RoundingMode.HALF_UP);

            PaymentKnockoff knockoff = new PaymentKnockoff();
            knockoff.setPayment(payment);
            knockoff.setCashSaleId(bill.getDocumentId());
            knockoff.setKnockedOffAmount(applied);
            knockoff.setRemainingBalance(leftOver);
            knockoff.setCreatedAt(now);
            knockoffs.save(knockoff);

            bill.setOutstandingAmount(leftOver);
            refreshBillStatus(bill);
            cashSales.save(bill);

            remaining = remaining.subtract(applied).setScale(2, RoundingMode.HALF_UP);
        }
    }

    /** Puts every bill this payment touched back the way it was. */
    private void reverse(Payment payment) {
        for (PaymentKnockoff knockoff : knockoffs.findByPaymentPaymentIdOrderByKnockoffIdAsc(payment.getPaymentId())) {
            CashSale bill = cashSales.findById(knockoff.getCashSaleId()).orElse(null);
            if (bill == null) {
                continue;
            }
            bill.setOutstandingAmount(
                    scale(bill.getOutstandingAmount()).add(scale(knockoff.getKnockedOffAmount())));
            refreshBillStatus(bill);
            cashSales.save(bill);
        }
        knockoffs.deleteByPaymentPaymentId(payment.getPaymentId());
    }

    /** The bill's status follows what it still owes, never what was applied. */
    private void refreshBillStatus(CashSale bill) {
        BigDecimal outstanding = scale(bill.getOutstandingAmount());
        BigDecimal total = scale(bill.getTotalAmount());

        if (outstanding.signum() == 0) {
            bill.setStatus(SalesDocumentStatus.PAID);
        } else if (outstanding.compareTo(total) < 0) {
            bill.setStatus(SalesDocumentStatus.PARTIALLY_PAID);
        } else {
            bill.setStatus(SalesDocumentStatus.CASH_SALES);
        }
    }

    // ------------------------------------------------------------------ validation

    /** The payment's own number: a fresh PM one, or one already issued that is being reused. */
    private String numberFor(String reused) {
        if (reused == null || reused.isBlank()) {
            return numbers.next(DocumentType.PAYMENT);
        }
        String clean = reused.trim();
        if (!numbers.isIssued(clean)) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE,
                    "A payment can only reuse a document number that has already been issued.");
        }
        return clean;
    }

    private void validateForm(Form form) {
        // E-1: "Customer, bill, payment amount and payment type are required".
        if (form.customerId() == null || form.paymentTypeId() == null
                || form.amount() == null || form.amount().signum() <= 0) {
            throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE);
        }
    }

    private List<CashSale> requireBills(Integer customerId, List<Integer> cashSaleIds, BigDecimal amount) {
        if (cashSaleIds == null || cashSaleIds.isEmpty()) {
            throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE);
        }
        if (cashSaleIds.size() > MAX_BILLS) {
            throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                    "A payment shall knock off at least 1 bill and shall not knock off more than "
                            + MAX_BILLS + " bills.");
        }

        List<CashSale> bills = new ArrayList<>();
        for (Integer id : cashSaleIds) {
            CashSale bill = cashSales.findById(id)
                    .orElseThrow(() -> new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                            "A selected bill no longer exists."));
            if (bill.isDeleted()
                    || !bill.getCustomer().getCustomerId().equals(customerId)
                    || scale(bill.getOutstandingAmount()).signum() <= 0) {
                throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                        "Every selected bill must belong to the customer and still owe money.");
            }
            bills.add(bill);
        }

        // CUBS_05 rule: oldest bill first.
        bills.sort(Comparator
                .comparing(CashSale::getDocumentDate)
                .thenComparing(CashSale::getDocumentId));

        BigDecimal totalOutstanding = bills.stream()
                .map(bill -> scale(bill.getOutstandingAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // E-3: "The payment amount exceeds the total outstanding balance of the selected bills".
        if (scale(amount).compareTo(totalOutstanding) > 0) {
            throw new CubsException(ErrorCode.PAYMENT_EXCEEDS_OUTSTANDING);
        }
        return bills;
    }

    private Customer requireCustomer(Integer customerId) {
        return customers.findById(customerId)
                .orElseThrow(() -> new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                        "The selected customer no longer exists."));
    }

    private PaymentType requirePaymentType(Integer paymentTypeId) {
        PaymentType type = paymentTypes.findById(paymentTypeId)
                .orElseThrow(() -> new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                        "The selected payment type no longer exists."));
        // CUBS_05 constraint: chosen from the active payment types.
        if (type.getStatus() != RecordStatus.ACTIVE) {
            throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE,
                    "The selected payment type is no longer offered.");
        }
        return type;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
