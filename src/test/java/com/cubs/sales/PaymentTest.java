package com.cubs.sales;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeRepository;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.payment.Payment;
import com.cubs.sales.payment.PaymentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CUBS_05: how a payment is spread across bills, and what happens when it is removed again.
 */
@SpringBootTest
@Transactional
class PaymentTest {

    @Autowired private PaymentService paymentService;
    @Autowired private CashSaleService cashSaleService;
    @Autowired private CustomerRepository customers;
    @Autowired private PaymentTypeRepository paymentTypes;
    @Autowired private com.cubs.masterdata.documentnumber.NumberGenerator numberGenerator;
    @Autowired private SessionContext session;
    @Autowired private Clock clock;

    private Customer customer;
    private PaymentType paymentType;

    @BeforeEach
    void setUp() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));

        customer = new Customer();
        customer.setCustomerName("Pay Customer " + UUID.randomUUID().toString().substring(0, 8));
        customer.setCustomerCode("P" + UUID.randomUUID().toString().substring(0, 8));
        customer.setPhone("0123456789");
        customer.setCreatedAt(LocalDateTime.now(clock));
        customer = customers.saveAndFlush(customer);

        paymentType = paymentTypes.findByStatusOrderByCodeAsc(RecordStatus.ACTIVE).get(0);
    }

    @AfterEach
    void tearDown() {
        session.clear();
    }

    // ------------------------------------------------------------------ allocation

    @Test
    @DisplayName("Paying a bill in full marks it Paid and leaves nothing outstanding")
    void fullPaymentMarksPaid() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        paymentService.create(form("100.00"), List.of(bill.getDocumentId()));

        CashSale reloaded = cashSaleService.load(bill.getDocumentId());
        assertThat(reloaded.getOutstandingAmount()).isEqualByComparingTo("0.00");
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.PAID);
    }

    @Test
    @DisplayName("A part payment leaves the bill Partially paid with the remainder outstanding")
    void partPaymentMarksPartiallyPaid() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        paymentService.create(form("40.00"), List.of(bill.getDocumentId()));

        CashSale reloaded = cashSaleService.load(bill.getDocumentId());
        assertThat(reloaded.getOutstandingAmount()).isEqualByComparingTo("60.00");
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.PARTIALLY_PAID);
    }

    @Test
    @DisplayName("One payment is applied to the oldest bill first")
    void allocatesOldestFirst() {
        CashSale newer = bill(LocalDate.now(clock), "100.00");
        CashSale older = bill(LocalDate.now(clock).minusDays(10), "100.00");

        // Both selected, but only enough money to clear the older one.
        paymentService.create(form("100.00"), List.of(newer.getDocumentId(), older.getDocumentId()));

        assertThat(cashSaleService.load(older.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("0.00");
        assertThat(cashSaleService.load(older.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.PAID);

        assertThat(cashSaleService.load(newer.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("100.00");
        assertThat(cashSaleService.load(newer.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.CASH_SALES);
    }

    @Test
    @DisplayName("A payment large enough for both clears them oldest first and spills over")
    void allocatesAcrossBills() {
        CashSale newer = bill(LocalDate.now(clock), "100.00");
        CashSale older = bill(LocalDate.now(clock).minusDays(10), "50.00");

        paymentService.create(form("120.00"),
                List.of(newer.getDocumentId(), older.getDocumentId()));

        assertThat(cashSaleService.load(older.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("0.00");
        assertThat(cashSaleService.load(newer.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("30.00");
        assertThat(cashSaleService.load(newer.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.PARTIALLY_PAID);
    }

    @Test
    @DisplayName("The knockoff records what each bill owed afterwards")
    void recordsRemainingBalance() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        Payment payment = paymentService.create(form("40.00"), List.of(bill.getDocumentId()));

        var knockoffs = paymentService.knockoffsOf(payment.getPaymentId());
        assertThat(knockoffs).hasSize(1);
        assertThat(knockoffs.get(0).getKnockedOffAmount()).isEqualByComparingTo("40.00");
        assertThat(knockoffs.get(0).getRemainingBalance()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("A payment is stored with its generated number and zero unapplied amount")
    void paymentIsNumbered() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        Payment payment = paymentService.create(form("10.00"), List.of(bill.getDocumentId()));

        assertThat(payment.getDocumentNumber()).startsWith("PM-");
        assertThat(payment.getUnappliedAmount()).isEqualByComparingTo("0.00");
        assertThat(payment.getDescription()).isEqualTo("Payments");
    }

    @Test
    @DisplayName("The cheque number is kept on the payment and can be read back")
    void chequeNumberIsKept() {
        CashSale bill = bill(LocalDate.now(clock), "25.30");

        Payment payment = paymentService.create(form("25.30", "CHQ-887711"),
                List.of(bill.getDocumentId()));

        assertThat(paymentService.load(payment.getPaymentId()).getChequeNumber())
                .isEqualTo("CHQ-887711");
    }

    @Test
    @DisplayName("A payment can carry the bill's own number, and then issues no payment number")
    void paymentReusesTheBillNumber() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");
        String nextPaymentNumber = numberGenerator.previewNext(DocumentType.PAYMENT);

        Payment payment = paymentService.create(form("100.00"), List.of(bill.getDocumentId()),
                bill.getDocumentNumber());

        assertThat(payment.getDocumentNumber())
                .as("the bill, its payment and its receipt are matched by one number")
                .isEqualTo(bill.getDocumentNumber());
        assertThat(numberGenerator.previewNext(DocumentType.PAYMENT))
                .as("a reused number must not consume one from the payment series")
                .isEqualTo(nextPaymentNumber);
    }

    @Test
    @DisplayName("A payment cannot reuse a number that has never been issued")
    void reusedNumberMustHaveBeenIssued() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        assertThatThrownBy(() -> paymentService.create(form("100.00"),
                List.of(bill.getDocumentId()), "CS-NEVER-ISSUED"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_INCOMPLETE);
    }

    @Test
    @DisplayName("A payment without a cheque stores no cheque number, not an empty string")
    void absentChequeIsNull() {
        CashSale bill = bill(LocalDate.now(clock), "10.00");

        Payment payment = paymentService.create(form("10.00", "   "), List.of(bill.getDocumentId()));

        assertThat(paymentService.load(payment.getPaymentId()).getChequeNumber()).isNull();
    }

    // ------------------------------------------------------------------ exceptional

    @Test
    @DisplayName("E-3: paying more than the bills owe is refused")
    void rejectsOverpayment() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        assertThatThrownBy(() -> paymentService.create(form("150.00"), List.of(bill.getDocumentId())))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_EXCEEDS_OUTSTANDING);
    }

    @Test
    @DisplayName("E-1: a payment needs an amount above zero")
    void rejectsZeroAmount() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");

        assertThatThrownBy(() -> paymentService.create(form("0.00"), List.of(bill.getDocumentId())))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_INCOMPLETE);
    }

    @Test
    @DisplayName("E-1: a payment needs at least one bill")
    void rejectsNoBills() {
        assertThatThrownBy(() -> paymentService.create(form("10.00"), List.of()))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_INCOMPLETE);
    }

    @Test
    @DisplayName("A bill that owes nothing cannot be selected")
    void rejectsSettledBill() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");
        paymentService.create(form("100.00"), List.of(bill.getDocumentId()));

        assertThatThrownBy(() -> paymentService.create(form("10.00"), List.of(bill.getDocumentId())))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_INCOMPLETE);
    }

    // ------------------------------------------------------------------ reversal

    @Test
    @DisplayName("A bounced cheque puts the bills it paid back into arrears")
    void bouncedChequeReturnsTheBills() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");
        Payment payment = paymentService.create(form("100.00"), List.of(bill.getDocumentId()));

        // The bill is settled while the cheque is believed good.
        assertThat(cashSaleService.load(bill.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("0.00");
        assertThat(payment.statusLabel()).isEqualTo("Paid");

        paymentService.bounce(payment.getPaymentId(), LocalDate.now(clock));

        CashSale reloaded = cashSaleService.load(bill.getDocumentId());
        assertThat(reloaded.getOutstandingAmount()).isEqualByComparingTo("100.00");
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.CASH_SALES);

        Payment bounced = paymentService.load(payment.getPaymentId());
        assertThat(bounced.isBounced()).isTrue();
        assertThat(bounced.getBouncedOn()).isEqualTo(LocalDate.now(clock));
        assertThat(bounced.statusLabel()).isEqualTo("Bounced");
        // The payment is still on the register: the cheque existed and failed.
        assertThat(paymentService.search(null, null, null))
                .anyMatch(found -> found.getPaymentId().equals(payment.getPaymentId()));
    }

    @Test
    @DisplayName("A cheque can only bounce once")
    void bounceIsOneWay() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");
        Payment payment = paymentService.create(form("100.00"), List.of(bill.getDocumentId()));
        paymentService.bounce(payment.getPaymentId(), LocalDate.now(clock));

        assertThatThrownBy(() -> paymentService.bounce(payment.getPaymentId(), LocalDate.now(clock)))
                .isInstanceOf(com.cubs.core.error.CubsException.class);

        // And the bill was not counted twice.
        assertThat(cashSaleService.load(bill.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("A-2: deleting a payment restores the bill and its status")
    void deleteReverses() {
        CashSale bill = bill(LocalDate.now(clock), "100.00");
        Payment payment = paymentService.create(form("100.00"), List.of(bill.getDocumentId()));

        paymentService.delete(payment.getPaymentId());

        CashSale reloaded = cashSaleService.load(bill.getDocumentId());
        assertThat(reloaded.getOutstandingAmount()).isEqualByComparingTo("100.00");
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.CASH_SALES);
        assertThat(paymentService.search(null, null, null))
                .noneMatch(found -> found.getPaymentId().equals(payment.getPaymentId()));
    }

    @Test
    @DisplayName("A-1: editing a payment recalculates the affected bills")
    void updateRecalculates() {
        CashSale first = bill(LocalDate.now(clock), "100.00");
        CashSale second = bill(LocalDate.now(clock).minusDays(3), "100.00");

        Payment payment = paymentService.create(form("100.00"), List.of(first.getDocumentId()));

        // Re-target the whole amount at the other bill.
        paymentService.update(payment.getPaymentId(), form("100.00"), List.of(second.getDocumentId()));

        assertThat(cashSaleService.load(first.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("100.00");
        assertThat(cashSaleService.load(first.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.CASH_SALES);

        assertThat(cashSaleService.load(second.getDocumentId()).getOutstandingAmount())
                .isEqualByComparingTo("0.00");
        assertThat(cashSaleService.load(second.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.PAID);
    }

    // ------------------------------------------------------------------ helpers

    private PaymentService.Form form(String amount) {
        return form(amount, null);
    }

    private PaymentService.Form form(String amount, String chequeNumber) {
        return new PaymentService.Form(customer.getCustomerId(), paymentType.getPaymentTypeId(),
                LocalDate.now(clock), new BigDecimal(amount), null, null, chequeNumber);
    }

    @Test
    @DisplayName("A cancelled bill leaves the payment list, and restoring brings it back")
    void cancelledBillIsNotOfferedForPayment() {
        CashSale sale = bill(LocalDate.now(clock), "100.00");

        assertThat(cashSaleService.outstandingFor(customer.getCustomerId()))
                .extracting(CashSale::getDocumentId)
                .contains(sale.getDocumentId());

        cashSaleService.setCancelled(sale.getDocumentId(), true);

        assertThat(cashSaleService.load(sale.getDocumentId()).getStatus())
                .isEqualTo(SalesDocumentStatus.CANCELLED);
        assertThat(cashSaleService.outstandingFor(customer.getCustomerId()))
                .as("a cancelled bill must never be offered for payment")
                .extracting(CashSale::getDocumentId)
                .doesNotContain(sale.getDocumentId());

        cashSaleService.setCancelled(sale.getDocumentId(), false);

        assertThat(cashSaleService.outstandingFor(customer.getCustomerId()))
                .extracting(CashSale::getDocumentId)
                .contains(sale.getDocumentId());
    }

    @Test
    @DisplayName("A bill knocked off by a payment cannot be cancelled")
    void aKnockedOffBillCannotBeCancelled() {
        CashSale sale = bill(LocalDate.now(clock), "100.00");
        paymentService.create(form("100.00"), List.of(sale.getDocumentId()));

        assertThatThrownBy(() -> cashSaleService.setCancelled(sale.getDocumentId(), true))
                .as("the knock-off would point at a document nobody owes")
                .isInstanceOf(com.cubs.core.error.CubsException.class);
    }

    private CashSale bill(LocalDate date, String amount) {
        return cashSaleService.create(
                new CashSaleService.Form(customer.getCustomerId(), null, date),
                List.of(new ItemInput("Service", "PCS", 1, new BigDecimal(amount))));
    }
}
