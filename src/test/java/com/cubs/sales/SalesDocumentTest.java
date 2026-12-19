package com.cubs.sales;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationService;
import com.cubs.sales.transfer.TransferMode;
import com.cubs.sales.transfer.TransferService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import jakarta.persistence.EntityManager;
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
 * CUBS_03, CUBS_04 and CUBS_13 against the real schema.
 *
 * <p>The transfer arithmetic is the most intricate logic in the product, so it gets the most
 * assertions: what moves, what remains, and which status follows.</p>
 */
@SpringBootTest
@Transactional
class SalesDocumentTest {

    @Autowired private QuotationService quotationService;
    @Autowired private CashSaleService cashSaleService;
    @Autowired private TransferService transferService;
    @Autowired private CustomerRepository customers;
    @Autowired private SessionContext session;
    @Autowired private EntityManager entityManager;
    @Autowired private Clock clock;

    private Customer customer;

    @BeforeEach
    void setUp() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));

        customer = new Customer();
        customer.setCustomerName("Test Customer " + UUID.randomUUID().toString().substring(0, 8));
        customer.setCustomerCode("T" + UUID.randomUUID().toString().substring(0, 8));
        customer.setPhone("0123456789");
        customer.setCreatedAt(LocalDateTime.now(clock));
        customer = customers.saveAndFlush(customer);
    }

    @AfterEach
    void tearDown() {
        session.clear();
    }

    // ------------------------------------------------------------------ CUBS_03

    @Test
    @DisplayName("A transfer links the quotation and the bill it produced, both ways")
    void transferRecordsTheLinkBothWays() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 2, "10.00")));
        var sale = transferService.transfer(quotation.getDocumentId(),
                com.cubs.sales.transfer.TransferMode.WHOLE, List.of());

        var links = transferService.transfersOf(quotation.getDocumentId());
        assertThat(links).hasSize(1);
        assertThat(links.get(0).cashSaleNumber()).isEqualTo(sale.getDocumentNumber());
        assertThat(links.get(0).quotationNumber()).isEqualTo(quotation.getDocumentNumber());

        var origin = transferService.originOf(sale.getDocumentId());
        assertThat(origin).isNotNull();
        assertThat(origin.quotationNumber()).isEqualTo(quotation.getDocumentNumber());
    }
    @Test
    @DisplayName("Loading a document initialises its lines, so a screen can show them")
    void loadInitialisesTheLines() {
        Quotation created = quotationService.create(form(null),
                List.of(item("Widget", 1, "10.00"), item("Gadget", 2, "5.00")));

        entityManager.flush();
        entityManager.clear();

        Quotation loaded = quotationService.load(created.getDocumentId());
        // The screen holds a detached document: with an uninitialised lazy collection this
        // throws, which is exactly the bug that emptied the line grid.
        entityManager.detach(loaded);

        assertThat(loaded.getItems()).hasSize(2);
        assertThat(loaded.getItems().get(0).getDescription()).isEqualTo("Widget");
    }
    @Test
    @DisplayName("The customer name can be overridden on the form and is what the document keeps")
    void customerNameCanBeOverridden() {
        Quotation quotation = quotationService.create(
                new com.cubs.sales.quotation.QuotationService.Form(customer.getCustomerId(),
                        null, null, null, null, null, "Typed On The Form"),
                List.of(item("Widget", 1, "10.00")));

        assertThat(quotation.displayCustomerName()).isEqualTo("Typed On The Form");
        assertThat(quotation.getCustomerName()).isEqualTo("Typed On The Form");
        assertThat(quotation.getCustomer().getCustomerName()).isNotEqualTo("Typed On The Form");
    }

    @Test
    @DisplayName("A negative unit price is accepted as a discount line")
    void negativePriceIsADiscount() {
        Quotation quotation = quotationService.create(form(null), List.of(
                item("Widget", 1, "100.00"),
                new ItemInput("Discount", "PCS", 1, new java.math.BigDecimal("-20.00"))));

        assertThat(quotation.getTotalAmount()).isEqualByComparingTo("80.00");
    }
    @Test
    @DisplayName("A quotation computes every line total and the document total")
    void quotationTotals() {
        Quotation quotation = quotationService.create(form(null),
                List.of(item("Widget", 3, "12.50"), item("Gadget", 2, "100.00")));

        assertThat(quotation.getItems()).hasSize(2);
        assertThat(quotation.getItems().get(0).getTotalPrice()).isEqualByComparingTo("37.50");
        assertThat(quotation.getItems().get(1).getTotalPrice()).isEqualByComparingTo("200.00");
        assertThat(quotation.getSubtotal()).isEqualByComparingTo("237.50");
        assertThat(quotation.getTaxAmount()).isEqualByComparingTo("0.00");
        assertThat(quotation.getTotalAmount()).isEqualByComparingTo("237.50");
        assertThat(quotation.getStatus()).isEqualTo(SalesDocumentStatus.QUOTATION);
    }

    @Test
    @DisplayName("A new quotation starts with the whole quantity remaining")
    void quotationRemainingStartsFull() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 5, "10.00")));

        assertThat(quotation.getItems().get(0).getRemainingQty()).isEqualTo(5);
        assertThat(quotation.getItems().get(0).getTransferredQty()).isZero();
    }

    @Test
    @DisplayName("E-1: a document needs at least one complete item")
    void requiresAtLeastOneCompleteItem() {
        assertThatThrownBy(() -> quotationService.create(form(null), List.of()))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_INCOMPLETE);

        assertThatThrownBy(() -> quotationService.create(form(null),
                List.of(new ItemInput("Widget", "PCS", 1, null))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_INCOMPLETE);
    }

    @Test
    @DisplayName("E-1: a zero quantity is rejected")
    void requiresPositiveQuantity() {
        assertThatThrownBy(() -> quotationService.create(form(null), List.of(item("Widget", 0, "10.00"))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_INCOMPLETE);
    }

    @Test
    @DisplayName("E-2: a repeated document number is rejected")
    void rejectsDuplicateNumber() {
        Quotation first = quotationService.create(form(null), List.of(item("Widget", 1, "10.00")));

        assertThatThrownBy(() -> quotationService.create(form(first.getDocumentNumber()),
                List.of(item("Widget", 1, "10.00"))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_DUPLICATE);
    }

    @Test
    @DisplayName("The user may override the generated document number")
    void acceptsChosenNumber() {
        String chosen = "MANUAL-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Quotation quotation = quotationService.create(form(chosen), List.of(item("Widget", 1, "10.00")));

        assertThat(quotation.getDocumentNumber()).isEqualTo(chosen);
    }

    @Test
    @DisplayName("Editing an untouched quotation replaces the lines and the total")
    void updatesQuotation() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 1, "10.00")));

        Quotation updated = quotationService.update(quotation.getDocumentId(), form(null),
                List.of(item("Widget", 4, "10.00")));

        assertThat(updated.getItems()).hasSize(1);
        assertThat(updated.getTotalAmount()).isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("Deleting removes the quotation from the active list but keeps the row")
    void deleteIsSoft() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 1, "10.00")));

        quotationService.delete(quotation.getDocumentId());

        assertThat(quotationService.search(null, null, false))
                .noneMatch(found -> found.getDocumentId().equals(quotation.getDocumentId()));
        assertThat(quotationService.search(null, null, true))
                .anyMatch(found -> found.getDocumentId().equals(quotation.getDocumentId()));
    }

    // ------------------------------------------------------------------ CUBS_13

    @Test
    @DisplayName("Transferring the whole bill empties it and marks it Transferred")
    void transferWholeBill() {
        Quotation quotation = quotationService.create(form(null),
                List.of(item("Widget", 3, "10.00"), item("Gadget", 2, "35.00")));

        CashSale sale = transferService.transfer(quotation.getDocumentId(), TransferMode.WHOLE, List.of());

        assertThat(sale.getDocumentNumber()).startsWith("CS-");
        assertThat(sale.getTotalAmount()).isEqualByComparingTo("100.00");
        assertThat(sale.getOutstandingAmount()).isEqualByComparingTo("100.00");
        assertThat(sale.getSourceQuotationId()).isEqualTo(quotation.getDocumentId());
        assertThat(sale.getItems()).hasSize(2);

        Quotation reloaded = quotationService.load(quotation.getDocumentId());
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.TRANSFERRED);
        assertThat(reloaded.getItems()).allMatch(line -> line.getRemainingQty() == 0);
        assertThat(reloaded.getItems()).allMatch(line -> line.getTransferredQty() > 0);
    }

    @Test
    @DisplayName("Transferring part of a line leaves the rest available and marks it Partially transferred")
    void transferByItemPartially() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 10, "10.00")));
        Integer lineId = quotation.getItems().get(0).getLineItemId();

        transferService.transfer(quotation.getDocumentId(), TransferMode.ITEM,
                List.of(new TransferService.Line(lineId, 4)));

        Quotation reloaded = quotationService.load(quotation.getDocumentId());
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.PARTIALLY_TRANSFERRED);
        assertThat(reloaded.getItems().get(0).getTransferredQty()).isEqualTo(4);
        assertThat(reloaded.getItems().get(0).getRemainingQty()).isEqualTo(6);
    }

    @Test
    @DisplayName("Two partial transfers add up, and the second one finishes the bill")
    void successivePartialTransfers() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 10, "10.00")));
        Integer lineId = quotation.getItems().get(0).getLineItemId();

        transferService.transfer(quotation.getDocumentId(), TransferMode.ITEM,
                List.of(new TransferService.Line(lineId, 4)));
        transferService.transfer(quotation.getDocumentId(), TransferMode.ITEM,
                List.of(new TransferService.Line(lineId, 6)));

        Quotation reloaded = quotationService.load(quotation.getDocumentId());
        assertThat(reloaded.getItems().get(0).getTransferredQty()).isEqualTo(10);
        assertThat(reloaded.getItems().get(0).getRemainingQty()).isZero();
        assertThat(reloaded.getStatus()).isEqualTo(SalesDocumentStatus.TRANSFERRED);
    }

    @Test
    @DisplayName("E-1: transferring more than remains is rejected")
    void rejectsOverTransfer() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 5, "10.00")));
        Integer lineId = quotation.getItems().get(0).getLineItemId();

        assertThatThrownBy(() -> transferService.transfer(quotation.getDocumentId(),
                TransferMode.ITEM, List.of(new TransferService.Line(lineId, 6))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TRANSFER_QUANTITY_INVALID);
    }

    @Test
    @DisplayName("E-1: a zero quantity is rejected")
    void rejectsZeroTransfer() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 5, "10.00")));
        Integer lineId = quotation.getItems().get(0).getLineItemId();

        assertThatThrownBy(() -> transferService.transfer(quotation.getDocumentId(),
                TransferMode.ITEM, List.of(new TransferService.Line(lineId, 0))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TRANSFER_QUANTITY_INVALID);
    }

    @Test
    @DisplayName("E-2: transferring an exhausted quotation is rejected")
    void rejectsSecondFullTransfer() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 2, "10.00")));
        transferService.transfer(quotation.getDocumentId(), TransferMode.WHOLE, List.of());

        assertThatThrownBy(() -> transferService.transfer(quotation.getDocumentId(),
                TransferMode.WHOLE, List.of()))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.QUOTATION_ALREADY_TRANSFERRED);
    }

    @Test
    @DisplayName("A transferred quotation can no longer be edited or deleted")
    void transferredQuotationIsFrozen() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 2, "10.00")));
        transferService.transfer(quotation.getDocumentId(), TransferMode.WHOLE, List.of());

        assertThatThrownBy(() -> quotationService.delete(quotation.getDocumentId()))
                .isInstanceOf(CubsException.class);

        assertThatThrownBy(() -> quotationService.update(quotation.getDocumentId(), form(null),
                List.of(item("Widget", 1, "10.00"))))
                .isInstanceOf(CubsException.class);
    }

    @Test
    @DisplayName("The transfer preview matches what the transfer then produces")
    void previewMatchesResult() {
        Quotation quotation = quotationService.create(form(null),
                List.of(item("Widget", 4, "12.50"), item("Gadget", 1, "100.00")));
        Integer lineId = quotation.getItems().get(0).getLineItemId();

        TransferService.Preview preview = transferService.preview(quotation.getDocumentId(),
                TransferMode.ITEM, List.of(new TransferService.Line(lineId, 2)));

        CashSale sale = transferService.transfer(quotation.getDocumentId(), TransferMode.ITEM,
                List.of(new TransferService.Line(lineId, 2)));

        assertThat(preview.total()).isEqualByComparingTo("25.00");
        assertThat(sale.getTotalAmount()).isEqualByComparingTo(preview.total());
    }

    @Test
    @DisplayName("A transfer is recorded with its lines")
    void transferIsRecorded() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 3, "10.00")));

        transferService.transfer(quotation.getDocumentId(), TransferMode.WHOLE, List.of());

        assertThat(transferService.historyOf(quotation.getDocumentId())).hasSize(1);
        assertThat(transferService.historyOf(quotation.getDocumentId()).get(0).getTotalAmount())
                .isEqualByComparingTo("30.00");
    }

    // ------------------------------------------------------------------ CUBS_04

    @Test
    @DisplayName("A cash sale starts fully outstanding")
    void cashSaleStartsOutstanding() {
        CashSale sale = cashSaleService.create(cashForm(), List.of(item("Widget", 2, "15.00")));

        assertThat(sale.getStatus()).isEqualTo(SalesDocumentStatus.CASH_SALES);
        assertThat(sale.getTotalAmount()).isEqualByComparingTo("30.00");
        assertThat(sale.getOutstandingAmount()).isEqualByComparingTo("30.00");
        assertThat(sale.getDocumentNumber()).startsWith("CS-");
    }

    @Test
    @DisplayName("Outstanding bills come back oldest first, which is the CUBS_05 allocation order")
    void outstandingBillsAreOldestFirst() {
        CashSale later = cashSaleService.create(
                new CashSaleService.Form(customer.getCustomerId(), null, LocalDate.now(clock)),
                List.of(item("Later", 1, "10.00")));
        CashSale earlier = cashSaleService.create(
                new CashSaleService.Form(customer.getCustomerId(), null, LocalDate.now(clock).minusDays(5)),
                List.of(item("Earlier", 1, "20.00")));

        List<CashSale> outstanding = cashSaleService.outstandingFor(customer.getCustomerId());

        assertThat(outstanding).hasSize(2);
        assertThat(outstanding.get(0).getDocumentId()).isEqualTo(earlier.getDocumentId());
        assertThat(outstanding.get(1).getDocumentId()).isEqualTo(later.getDocumentId());
    }


    @Test
    @DisplayName("Renaming a customer does not rewrite a document that was already issued")
    void snapshotSurvivesACustomerRename() {
        String original = customer.getCustomerName();
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 1, "10.00")));

        assertThat(quotation.getCustomerName()).isEqualTo(original);

        // Rename the customer afterwards.
        customer.setCustomerName("Renamed " + UUID.randomUUID().toString().substring(0, 8));
        customers.saveAndFlush(customer);

        Quotation reloaded = quotationService.load(quotation.getDocumentId());
        assertThat(reloaded.getCustomerName())
                .as("the document keeps the name it was issued under")
                .isEqualTo(original);
        assertThat(reloaded.displayCustomerName()).isEqualTo(original);
    }

    @Test
    @DisplayName("A transfer carries the quotation snapshot onto the new cash sale")
    void transferCopiesTheSnapshot() {
        Quotation quotation = quotationService.create(form(null), List.of(item("Widget", 2, "10.00")));
        String original = quotation.getCustomerName();

        customer.setCustomerName("Renamed after issue " + UUID.randomUUID().toString().substring(0, 6));
        customers.saveAndFlush(customer);

        var sale = transferService.transfer(quotation.getDocumentId(), TransferMode.WHOLE, List.of());

        assertThat(sale.getCustomerName())
                .as("the bill prints as the quotation did")
                .isEqualTo(original);
    }
    // ------------------------------------------------------------------ helpers

    private QuotationService.Form form(String number) {
        return new QuotationService.Form(customer.getCustomerId(), null, null, null, number, null);
    }

    private CashSaleService.Form cashForm() {
        return new CashSaleService.Form(customer.getCustomerId(), null, null);
    }

    private ItemInput item(String description, int quantity, String unitPrice) {
        return new ItemInput(description, "PCS", quantity, new BigDecimal(unitPrice));
    }

    @Test
    @DisplayName("A cash sale kept back at the tender dialog leaves the register and the payment list")
    void cancelledTenderBillIsWithdrawn() {
        CashSale sale = cashSaleService.create(cashForm(), List.of(item("Widget", 1, "25.30")));

        assertThat(cashSaleService.search(null, null, false))
                .anyMatch(found -> found.getDocumentId().equals(sale.getDocumentId()));
        assertThat(cashSaleService.outstandingFor(customer.getCustomerId()))
                .anyMatch(found -> found.getDocumentId().equals(sale.getDocumentId()));

        // What the cash sale form does when Cancel is pressed in the payment dialog.
        cashSaleService.delete(sale.getDocumentId());

        assertThat(cashSaleService.search(null, null, false))
                .as("a bill the operator cancelled must not stay in the register")
                .noneMatch(found -> found.getDocumentId().equals(sale.getDocumentId()));
        assertThat(cashSaleService.outstandingFor(customer.getCustomerId()))
                .as("and must never be offered for payment")
                .noneMatch(found -> found.getDocumentId().equals(sale.getDocumentId()));
    }

    @Test
    @DisplayName("A cash sale keeps the references typed on it")
    void cashSaleKeepsItsOwnReferences() {
        var customer = customers.findAll().stream().findFirst().orElseThrow();
        var sale = cashSaleService.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null, null, "PO-4711", "DO-22"),
                List.of(new ItemInput("Service", "PCS", 1, new BigDecimal("10.00"))));

        var loaded = cashSaleService.load(sale.getDocumentId());

        assertThat(loaded.getRef1()).isEqualTo("PO-4711");
        assertThat(loaded.getRef2()).isEqualTo("DO-22");
    }}
