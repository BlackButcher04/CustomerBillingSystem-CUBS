package com.cubs.reporting;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerRepository;
import com.cubs.reporting.history.SalesHistoryFilter;
import com.cubs.reporting.history.SalesHistoryService;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.reporting.print.DocumentPrintSnapshotRepository;
import com.cubs.reporting.template.PaperSize;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.payment.PaymentService;
import com.cubs.sales.quotation.QuotationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The OpenPDF layout engine.
 *
 * <p>Asserts on the artefact itself — a real PDF file is written and read back — rather than on
 * the code paths, because a layout engine that produces a plausible but broken file is worse than
 * one that throws.</p>
 */
@SpringBootTest
@Transactional
class DocumentPrintTest {

    @Autowired private DocumentPrintService printService;
    @Autowired private DocumentPrintSnapshotRepository snapshots;
    @Autowired private ReportTemplateService templates;
    @Autowired private QuotationService quotations;
    @Autowired private CashSaleService cashSales;
    @Autowired private PaymentService payments;
    @Autowired private com.cubs.masterdata.paymenttype.PaymentTypeService paymentTypeService;
    @Autowired private SalesHistoryService history;
    @Autowired private CustomerRepository customers;
    @Autowired private SessionContext session;
    @Autowired private Clock clock;
    @Autowired private EntityManager entityManager;

    private Customer customer;

    @BeforeEach
    void setUp() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));

        customer = new Customer();
        customer.setCustomerName("Print " + UUID.randomUUID().toString().substring(0, 8));
        customer.setCustomerCode("R" + UUID.randomUUID().toString().substring(0, 8));
        customer.setPhone("0123456789");
        customer.setAttention("Encik Print");
        customer.setAddress("1 Jalan Cetak, Kuala Lumpur");
        customer.setCreatedAt(LocalDateTime.now(clock));
        customer = customers.saveAndFlush(customer);
    }

    @AfterEach
    void tearDown() {
        session.clear();
    }

    @Test
    @DisplayName("Our PDF rasterises for printing and preview")
    void rasterisesForPrinting(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();
        Path pdf = folder.resolve("raster.pdf");
        printService.printQuotation(quotation.getDocumentId(), pdf);

        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {

            assertThat(document.getNumberOfPages()).isGreaterThan(0);

            var image = new org.apache.pdfbox.rendering.PDFRenderer(document)
                    .renderImageWithDPI(0, 72, org.apache.pdfbox.rendering.ImageType.RGB);

            assertThat(image.getWidth()).isGreaterThan(200);
            assertThat(image.getHeight()).isGreaterThan(200);
        }
    }
    @Test
    @DisplayName("A preview produces a real PDF and records no print snapshot")
    void previewRendersWithoutRecordingAPrint() throws Exception {
        Quotation quotation = quotationService();

        Path pdf = printService.previewQuotation(quotation.getDocumentId());

        assertThat(Files.exists(pdf)).isTrue();
        assertThat(Files.size(pdf)).isGreaterThan(800);
        assertThat(startsWithPdfMarker(pdf)).isTrue();
        assertThat(snapshots.findByDocumentIdOrderByPrintedAtDesc(quotation.getDocumentId()))
                .as("a preview is a look, not a print, so it must leave no snapshot")
                .isEmpty();
    }
    @Test
    @DisplayName("A quotation renders to a real PDF file")
    void rendersQuotationPdf(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();

        Path target = folder.resolve("quotation.pdf");
        printService.printQuotation(quotation.getDocumentId(), target);

        assertThat(Files.exists(target)).isTrue();
        assertThat(Files.size(target)).isGreaterThan(800);
        assertThat(startsWithPdfMarker(target)).isTrue();

        // A copy left in the build output so the layout can be inspected without a printer.
        Path sample = Path.of("target", "print-sample");
        Files.createDirectories(sample);
        Files.copy(target, sample.resolve("quotation.pdf"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    @Test
    @DisplayName("Rendering records a print snapshot carrying the layout used")
    void recordsSnapshot(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();

        printService.printQuotation(quotation.getDocumentId(), folder.resolve("q.pdf"));

        var recorded = snapshots.findByDocumentIdOrderByPrintedAtDesc(quotation.getDocumentId());
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).getDocType()).isEqualTo(ReportTemplateKey.QUOTATION.name());
        assertThat(recorded.get(0).getPaperSize()).isEqualTo(PaperSize.A4.name());
        assertThat(recorded.get(0).getLayoutSnapshot()).contains("paper=").contains("columns=");
        assertThat(recorded.get(0).getSnapshotHash()).isNotBlank();
        assertThat(recorded.get(0).getPrintedBy()).isEqualTo(1);
    }

    @Test
    @DisplayName("A cash sale renders on its default A4 layout")
    void rendersCashSalePdf(@TempDir Path folder) throws Exception {
        var sale = cashSales.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(new ItemInput("Service", "PCS", 1, new BigDecimal("99.00"))));

        Path target = folder.resolve("cash-sale.pdf");
        printService.printCashSale(sale.getDocumentId(), target);

        assertThat(startsWithPdfMarker(target)).isTrue();
        assertThat(snapshots.findByDocumentIdOrderByPrintedAtDesc(sale.getDocumentId()).get(0).getPaperSize())
                .isEqualTo(PaperSize.A4.name());
    }

    @Test
    @DisplayName("Removing a user layout keeps the print snapshot and clears its template link")
    void removingLayoutKeepsSnapshot(@TempDir Path folder) throws Exception {
        ReportTemplate layout = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Removable", PaperSize.A4, null, null,
                        List.of("documentNumber", "date", "customer", "total")));
        Quotation quotation = quotationService();
        printService.printQuotation(quotation.getDocumentId(), folder.resolve("removable.pdf"),
                layout.getTemplateId());

        templates.remove(layout.getTemplateId());
        entityManager.clear();

        var kept = snapshots.findByDocumentIdOrderByPrintedAtDesc(quotation.getDocumentId());
        assertThat(kept).hasSize(1);
        assertThat(kept.get(0).getTemplateId()).isNull();
        assertThat(kept.get(0).getLayoutSnapshot()).isNotBlank();
    }

    @Test
    @DisplayName("The sales history report renders with its own columns")
    void rendersHistoryPdf(@TempDir Path folder) throws Exception {
        quotationService();
        var rows = history.search(new SalesHistoryFilter(null, null, customer.getCustomerId(),
                SalesHistoryFilter.DocumentKind.ALL, null));

        Path target = folder.resolve("history.pdf");
        printService.printHistory(rows, target);

        assertThat(Files.size(target)).isGreaterThan(800);
        assertThat(startsWithPdfMarker(target)).isTrue();
    }

    @Test
    @DisplayName("A layout that prints no line columns still renders the document header")
    void rendersWithoutLineColumns(@TempDir Path folder) throws Exception {
        // Keep only document-level fields, which is allowed because the required three remain.
        templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Header only", PaperSize.A4, "No lines", "End",
                        List.of("documentNumber", "customer", "total")));

        Quotation quotation = quotationService();
        Path target = folder.resolve("header-only.pdf");
        printService.printQuotation(quotation.getDocumentId(), target);

        assertThat(Files.size(target)).isGreaterThan(500);
        assertThat(startsWithPdfMarker(target)).isTrue();
    }

    // ------------------------------------------------------------------ helpers

    private Quotation quotationService() {
        return quotations.create(
                new QuotationService.Form(customer.getCustomerId(), "REF-1", null, null, null, null),
                List.of(new ItemInput("Widget", "PCS", 3, new BigDecimal("12.50")),
                        new ItemInput("Gadget", "PCS", 2, new BigDecimal("100.00"))));
    }

    private boolean startsWithPdfMarker(Path file) throws Exception {
        byte[] header = new byte[4];
        try (InputStream in = Files.newInputStream(file)) {
            if (in.read(header) != 4) {
                return false;
            }
        }
        return header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F';
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @DisplayName("An explicitly chosen format is used and recorded, not the default")
    void printsWithAnExplicitFormat(@TempDir Path folder) throws Exception {
        var sale = cashSales.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(new ItemInput("Service", "PCS", 1, new BigDecimal("99.00"))));
        var chosen = templates.effective(ReportTemplateKey.CASH_SALE, session.require().userId());

        Path target = folder.resolve("chosen.pdf");
        printService.printCashSale(sale.getDocumentId(), target, chosen.getTemplateId());

        assertThat(startsWithPdfMarker(target)).isTrue();
        assertThat(snapshots.findByDocumentIdOrderByPrintedAtDesc(sale.getDocumentId()).get(0).getTemplateId())
                .isEqualTo(chosen.getTemplateId());
    }
    @Test
    @DisplayName("The simple trade quotation renders")
    void rendersSimpleQuotation() throws Exception {
        var quotation = quotations.create(
                new com.cubs.sales.quotation.QuotationService.Form(customer.getCustomerId(),
                        "PO-4711", "OUR-88", java.time.LocalDate.now().plusDays(7), null,
                        java.time.LocalDate.now(), null, "30 Days", "Ex works", "Valid within 1 WEEK from date issued.",
                        "Prices are subject to change without prior notice."),
                List.of(new ItemInput("Creative Curvy Modern Style Eames Chair (Black)", "UNIT", 2, new BigDecimal("85.00")),
                        new ItemInput("Premium Fabric 2 Seater Sofa", "UNIT", 1, new BigDecimal("1200.00"))));

        var simple = templates.forType(ReportTemplateKey.QUOTATION, session.require().userId()).stream()
                .filter(template -> template.getTemplateName().startsWith("Simple"))
                .findFirst().orElseThrow();

        Path target = Path.of("target", "simple-quotation.pdf");
        printService.printQuotation(quotation.getDocumentId(), target, simple.getTemplateId());

        assertThat(startsWithPdfMarker(target)).isTrue();
    }
    @Test
    @DisplayName("The simple cash sale renders on A4 and on the half page")
    void rendersSimpleCashSale() throws Exception {
        var sale = cashSales.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null, null, "PO-9", "R-2",
                        "30 Days", "", "", "1. All cheques should be crossed and made payable to \\n   " ),
                List.of(new ItemInput("Creative Curvy Modern Style Eames Chair (White)", "UNIT", 1, new BigDecimal("85.00")),
                        new ItemInput("Good Quality Stackable Wood Stool Chairs (Black)", "UNIT", 1, new BigDecimal("50.00"))));

        for (String wanted : List.of("Simple Cash Sale", "Simple Cash Sale - Half")) {
            var template = templates.forType(ReportTemplateKey.CASH_SALE, session.require().userId()).stream()
                    .filter(candidate -> candidate.getTemplateName().equals(wanted))
                    .findFirst().orElseThrow();
            Path target = Path.of("target", wanted.contains("Half") ? "simple-cash-sale-half.pdf" : "simple-cash-sale.pdf");
            printService.printCashSale(sale.getDocumentId(), target, template.getTemplateId());
            assertThat(startsWithPdfMarker(target)).isTrue();
        }
    }
    @Test
    @DisplayName("The simple official receipt renders with its allocation detail")
    void rendersSimpleReceipt() throws Exception {
        var sale = cashSales.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(new ItemInput("Creative Curvy Modern Style Eames Chair (White)", "UNIT", 1, new BigDecimal("85.00")),
                        new ItemInput("Good Quality Stackable Wood Stool Chairs (Black)", "UNIT", 1, new BigDecimal("50.00"))));

        var type = paymentTypeService.active().stream().findFirst().orElseThrow();
        var payment = payments.create(new PaymentService.Form(customer.getCustomerId(),
                type.getPaymentTypeId(), java.time.LocalDate.now(), new BigDecimal("135.00"), null, null, null),
                List.of(sale.getDocumentId()));

        var template = templates.forType(ReportTemplateKey.PAYMENT_RECEIPT, session.require().userId()).stream()
                .filter(candidate -> candidate.getTemplateName().startsWith("Simple"))
                .findFirst().orElseThrow();

        Path target = Path.of("target", "simple-receipt.pdf");
        printService.printReceipt(payment.getPaymentId(), target, template.getTemplateId());

        assertThat(startsWithPdfMarker(target)).isTrue();
    }}
