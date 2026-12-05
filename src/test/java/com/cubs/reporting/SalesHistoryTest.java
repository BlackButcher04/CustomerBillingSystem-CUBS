package com.cubs.reporting;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.reporting.export.ExcelExporter;
import com.cubs.reporting.history.SalesHistoryFilter;
import com.cubs.reporting.history.SalesHistoryRow;
import com.cubs.reporting.history.SalesHistoryService;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.quotation.QuotationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CUBS_06: the merged history and its Excel download. */
@SpringBootTest
@Transactional
class SalesHistoryTest {

    @Autowired private SalesHistoryService historyService;
    @Autowired private QuotationService quotationService;
    @Autowired private CashSaleService cashSaleService;
    @Autowired private CustomerRepository customers;
    @Autowired private SessionContext session;
    @Autowired private ExcelExporter exporter;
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
        customer.setCustomerName("History " + UUID.randomUUID().toString().substring(0, 8));
        customer.setPhone("0123456789");
        customer.setCreatedAt(LocalDateTime.now(clock));
        customer = customers.saveAndFlush(customer);
    }

    @AfterEach
    void tearDown() {
        session.clear();
    }

    @Test
    @DisplayName("Quotations and cash sales appear in one list")
    void mergesBothKinds() {
        quotationService.create(form(), List.of(item("A", 1, "10.00")));
        cashSaleService.create(new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(item("B", 2, "20.00")));

        List<SalesHistoryRow> rows = historyService.search(
                new SalesHistoryFilter(null, null, customer.getCustomerId(),
                        SalesHistoryFilter.DocumentKind.ALL, null));

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(SalesHistoryRow::type)
                .containsExactlyInAnyOrder("Quotation", "Cash sale");
    }

    @Test
    @DisplayName("The document-type filter narrows to one kind")
    void filtersByType() {
        quotationService.create(form(), List.of(item("A", 1, "10.00")));
        cashSaleService.create(new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(item("B", 2, "20.00")));

        List<SalesHistoryRow> quotationsOnly = historyService.search(
                new SalesHistoryFilter(null, null, customer.getCustomerId(),
                        SalesHistoryFilter.DocumentKind.QUOTATION, null));

        assertThat(quotationsOnly).hasSize(1);
        assertThat(quotationsOnly.get(0).type()).isEqualTo("Quotation");
    }

    @Test
    @DisplayName("The date filter excludes documents outside the range")
    void filtersByDate() {
        quotationService.create(form(), List.of(item("A", 1, "10.00")));

        List<SalesHistoryRow> outside = historyService.search(
                new SalesHistoryFilter(LocalDate.now(clock).minusDays(30),
                        LocalDate.now(clock).minusDays(20),
                        customer.getCustomerId(),
                        SalesHistoryFilter.DocumentKind.ALL, null));

        assertThat(outside).isEmpty();
    }

    @Test
    @DisplayName("The total of the filtered record is the sum of the rows")
    void totalsTheRows() {
        quotationService.create(form(), List.of(item("A", 1, "10.00")));
        cashSaleService.create(new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(item("B", 2, "20.00")));

        List<SalesHistoryRow> rows = historyService.search(
                new SalesHistoryFilter(null, null, customer.getCustomerId(),
                        SalesHistoryFilter.DocumentKind.ALL, null));

        assertThat(historyService.totalOf(rows)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("The Excel download writes a readable workbook")
    void exportsWorkbook(@TempDir Path folder) throws Exception {
        Path target = folder.resolve("history.xlsx");

        exporter.write(target, "Sales history",
                List.of("Document number", "Total"),
                List.of(
                        List.<Object>of("QT-202612-0001", new BigDecimal("120.00")),
                        List.<Object>of("CS-202612-0001", new BigDecimal("30.50"))));

        assertThat(Files.exists(target)).isTrue();
        assertThat(Files.size(target)).isGreaterThan(0);

        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(Files.newInputStream(target))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Document number");
            assertThat(sheet.getRow(1).getCell(1).getNumericCellValue()).isEqualTo(120.00);
            assertThat(sheet.getLastRowNum()).isEqualTo(2);
        }
    }

    @Test
    @DisplayName("An export above the 5,000 record cap is refused")
    void refusesOversizedExport(@TempDir Path folder) {
        List<List<Object>> tooMany = java.util.stream.IntStream.range(0, ExcelExporter.MAX_ROWS + 1)
                .mapToObj(index -> List.<Object>of("row " + index, BigDecimal.ONE))
                .toList();

        assertThatThrownBy(() -> exporter.write(folder.resolve("big.xlsx"), "Big", List.of("A", "B"), tooMany))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("5000");
    }

    private QuotationService.Form form() {
        return new QuotationService.Form(customer.getCustomerId(), null, null, null, null, null);
    }

    private ItemInput item(String description, int quantity, String unitPrice) {
        return new ItemInput(description, "PCS", quantity, new BigDecimal(unitPrice));
    }
}
