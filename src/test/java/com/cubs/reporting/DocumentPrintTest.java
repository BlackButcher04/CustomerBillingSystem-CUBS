package com.cubs.reporting;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.companyprofile.CompanyProfileService;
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
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.io.IOException;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
    @Autowired private CompanyProfileService companyProfile;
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

    private ReportTemplate simpleTemplate(ReportTemplateKey key, String name) {
        return templates.forType(key, session.require().userId()).stream()
                .filter(template -> name.equals(template.getTemplateName()))
                .findFirst()
                .orElseThrow();
    }

    private int pageCount(Path pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
            return document.getNumberOfPages();
        }
    }

    private String textOf(Path pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        }
    }

    /** The vertical position of the first line containing the marker, measured from the top. */
    private float yOf(Path pdf, String marker) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
            final float[] found = {Float.NaN};
            PDFTextStripper stripper = new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> positions) throws IOException {
                    if (Float.isNaN(found[0]) && text.contains(marker) && !positions.isEmpty()) {
                        found[0] = positions.get(0).getYDirAdj();
                    }
                    super.writeString(text, positions);
                }
            };
            stripper.setSortByPosition(true);
            stripper.getText(document);
            return found[0];
        }
    }

    /** The horizontal strokes drawn on the first page, in PDF coordinates. */
    private List<Line2D.Float> horizontalLines(Path pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
            List<Line2D.Float> lines = new ArrayList<>();
            PDFGraphicsStreamEngine engine = new PDFGraphicsStreamEngine(document.getPage(0)) {
                private Point2D.Float current;

                @Override
                public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
                }

                @Override
                public void drawImage(PDImage pdImage) {
                }

                @Override
                public void clip(int windingRule) {
                }

                @Override
                public void moveTo(float x, float y) {
                    current = new Point2D.Float(x, y);
                }

                @Override
                public void lineTo(float x, float y) {
                    if (current != null && Math.abs(current.y - y) < 0.5f
                            && Math.abs(current.x - x) > 10f) {
                        lines.add(new Line2D.Float(current.x, current.y, x, y));
                    }
                    current = new Point2D.Float(x, y);
                }

                @Override
                public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
                }

                @Override
                public Point2D getCurrentPoint() {
                    return current;
                }

                @Override
                public void closePath() {
                }

                @Override
                public void endPath() {
                }

                @Override
                public void strokePath() {
                }

                @Override
                public void fillPath(int windingRule) {
                }

                @Override
                public void fillAndStrokePath(int windingRule) {
                }

                @Override
                public void shadingFill(COSName shadingName) {
                }
            };
            engine.processPage(document.getPage(0));
            return lines;
        }
    }

    @Test
    @DisplayName("Simple A4 quotation puts its two signature lines on the same row")
    void simpleQuotationSignatureLinesShareARow(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();
        Path target = folder.resolve("simple-quotation-signature-row.pdf");
        printService.printQuotation(quotation.getDocumentId(), target,
                simpleTemplate(ReportTemplateKey.QUOTATION, "Simple Quotation").getTemplateId());

        List<Line2D.Float> rules = horizontalLines(target);
        float bottom = Float.MAX_VALUE;
        for (Line2D.Float rule : rules) {
            bottom = Math.min(bottom, rule.y1);
        }
        float bottomRow = bottom;
        long onBottomRow = rules.stream()
                .filter(rule -> Math.abs(rule.y1 - bottomRow) < 0.5f)
                .count();
        assertThat(onBottomRow)
                .as("the left and right signature lines should share one row")
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("Simple A4 quotation makes each signature line half as long")
    void simpleQuotationSignatureLinesAreHalfLength(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();
        Path target = folder.resolve("simple-quotation-signature-half-width.pdf");
        printService.printQuotation(quotation.getDocumentId(), target,
                simpleTemplate(ReportTemplateKey.QUOTATION, "Simple Quotation").getTemplateId());

        List<Line2D.Float> rules = horizontalLines(target);
        float bottom = Float.MAX_VALUE;
        for (Line2D.Float rule : rules) {
            bottom = Math.min(bottom, rule.y1);
        }
        float bottomRow = bottom;
        List<Line2D.Float> signatureRules = rules.stream()
                .filter(rule -> Math.abs(rule.y1 - bottomRow) < 0.5f)
                .toList();
        assertThat(signatureRules).hasSize(2);
        assertThat(signatureRules).allSatisfy(rule -> assertThat(Math.abs(rule.x2 - rule.x1))
                .as("each signature line is half the width of its half-page cell")
                .isCloseTo(132.6f, org.assertj.core.data.Offset.offset(1.0f)));
    }

    @Test
    @DisplayName("Simple A4 quotation puts the terms below the total and removes the rule below them")
    void simpleQuotationTermsSitBelowTotalWithoutRule(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();
        Path target = folder.resolve("simple-quotation-terms.pdf");
        printService.printQuotation(quotation.getDocumentId(), target,
                simpleTemplate(ReportTemplateKey.QUOTATION, "Simple Quotation").getTemplateId());

        assertThat(yOf(target, "Validity"))
                .as("the terms should sit on the row below the total")
                .isGreaterThan(yOf(target, "Total (RM)"));

        float noteY = yOf(target, "Prices are subject to change");
        float closingY = yOf(target, "We hope that our quotation");
        float pageHeight = firstPageGeometry(target).height();
        boolean ruleBetween = horizontalLines(target).stream()
                .anyMatch(rule -> {
                    float fromTop = pageHeight - rule.y1;
                    return fromTop > noteY && fromTop < closingY;
                });
        assertThat(ruleBetween)
                .as("no rule should separate the terms from the closing message")
                .isFalse();
    }

    @Test
    @DisplayName("Simple A4 quotation reserves twenty lines and prints footer B above the signature")
    void simpleQuotationA4ReservesRowsAndPrintsFooter(@TempDir Path folder) throws Exception {
        Quotation quotation = quotationService();
        Path target = folder.resolve("simple-quotation-a4.pdf");
        printService.printQuotation(quotation.getDocumentId(), target,
                simpleTemplate(ReportTemplateKey.QUOTATION, "Simple Quotation").getTemplateId());

        assertThat(pageCount(target)).isEqualTo(1);
        String text = textOf(target);
        assertThat(text).contains("We hope that our quotation is favourable");
        assertThat(text).contains("Thank and regards.");
        assertThat(text).contains("Yours faithfully,");
        assertThat(text.indexOf("We hope that our quotation"))
                .isLessThan(text.indexOf("Yours faithfully,"));
        assertThat(yOf(target, "Total (RM)") - yOf(target, "Widget"))
                .as("the total must sit below the reserved twenty-line writing area")
                .isGreaterThan(180f);
    }

    @Test
    @DisplayName("Simple A4 cash sale prints its default terms as footer D above the signature")
    void simpleCashSaleA4PrintsFooter(@TempDir Path folder) throws Exception {
        var sale = cashSales.create(
                new CashSaleService.Form(customer.getCustomerId(), null, null),
                List.of(new ItemInput("Custom Cash Item", "UNIT", 1, new BigDecimal("85.00"))));
        Path target = folder.resolve("simple-cash-sale-a4.pdf");
        printService.printCashSale(sale.getDocumentId(), target,
                simpleTemplate(ReportTemplateKey.CASH_SALE, "Simple Cash Sale").getTemplateId());

        assertThat(pageCount(target)).isEqualTo(1);
        String text = textOf(target);
        assertThat(text).contains("Note :");
        assertThat(text).contains("All cheques should be crossed and made payable to "
                + companyProfile.get().getCompanyName());
        assertThat(text).contains("Goods sold are neither returnable nor refundable.");
        assertThat(text).contains("Authorised Signature");
        assertThat(text.indexOf("Goods sold are neither returnable"))
                .isLessThan(text.indexOf("Authorised Signature"));
        assertThat(yOf(target, "Total (RM)") - yOf(target, "Custom Cash Item"))
                .as("the total must sit below the reserved twenty-line writing area")
                .isGreaterThan(180f);
    }

    @Test
    @DisplayName("A user Simple layout prints its edited footer as B and D")
    void simpleLayoutsPrintEditedFooters(@TempDir Path folder) throws Exception {
        ReportTemplate quote = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("My Trade Quote", PaperSize.A4, null,
                        "First closing line\nSecond closing line",
                        List.of("documentNumber", "customer", "total"), null, null, true,
                        ReportTemplateService.STYLE_SIMPLE));
        Path quotePdf = printService.previewTemplate(quote.getTemplateId());
        try {
            assertThat(pageCount(quotePdf)).isEqualTo(1);
            String quoteText = textOf(quotePdf);
            assertThat(quoteText).contains("First closing line").contains("Second closing line");
            assertThat(quoteText).doesNotContain("We hope that our quotation");
            assertThat(quoteText).contains("Yours faithfully,");
            assertThat(quoteText.indexOf("First closing line"))
                    .isLessThan(quoteText.indexOf("Yours faithfully,"));
        } finally {
            Files.deleteIfExists(quotePdf);
        }

        ReportTemplate sale = templates.saveAsNew(ReportTemplateKey.CASH_SALE,
                new ReportTemplateService.Form("My Trade Cash Sale", PaperSize.A4, null,
                        "First term\nSecond term",
                        List.of("documentNumber", "customer", "total"), null, null, true,
                        ReportTemplateService.STYLE_SIMPLE));
        Path salePdf = printService.previewTemplate(sale.getTemplateId());
        try {
            assertThat(pageCount(salePdf)).isEqualTo(1);
            String saleText = textOf(salePdf);
            assertThat(saleText).contains("First term").contains("Second term");
            assertThat(saleText).doesNotContain("Goods sold are neither returnable");
            assertThat(saleText).contains("Authorised Signature");
            assertThat(saleText.indexOf("First term"))
                    .isLessThan(saleText.indexOf("Authorised Signature"));
        } finally {
            Files.deleteIfExists(salePdf);
        }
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
    }

    @Test
    @DisplayName("Every template previews its own layout with sample data and records no print")
    void previewsEveryTemplateWithSampleData() throws Exception {
        long snapshotsBefore = snapshots.count();
        List<ReportTemplate> all = new java.util.ArrayList<>();
        for (ReportTemplateKey key : ReportTemplateKey.values()) {
            all.addAll(templates.forType(key, session.require().userId()));
        }
        assertThat(all).as("the seeded layouts must be previewable").isNotEmpty();

        for (ReportTemplate template : all) {
            Path pdf = printService.previewTemplate(template.getTemplateId());
            try {
                assertThat(Files.exists(pdf))
                        .as("preview of %s", template.getTemplateName())
                        .isTrue();
                assertThat(Files.size(pdf)).isGreaterThan(800);
                assertThat(startsWithPdfMarker(pdf)).isTrue();
                try (org.apache.pdfbox.pdmodel.PDDocument document =
                             org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
                    assertThat(document.getNumberOfPages())
                            .as("pages in %s", template.getTemplateName())
                            .isGreaterThan(0);
                }
            } finally {
                Files.deleteIfExists(pdf);
            }
        }

        assertThat(snapshots.count())
                .as("previews never record a print snapshot")
                .isEqualTo(snapshotsBefore);
    }

    @Test
    @DisplayName("Half-page cash sale preview renders landscape and shorter than the full sheet")
    void halfPagePreviewUsesTheHalfSheet() throws Exception {
        List<ReportTemplate> cash = templates.forType(ReportTemplateKey.CASH_SALE, session.require().userId());
        ReportTemplate full = cash.stream()
                .filter(template -> "Simple Cash Sale".equals(template.getTemplateName()))
                .findFirst().orElseThrow();
        ReportTemplate half = cash.stream()
                .filter(template -> "Simple Cash Sale - Half".equals(template.getTemplateName()))
                .findFirst().orElseThrow();

        Path fullPdf = printService.previewTemplate(full.getTemplateId());
        Path halfPdf = printService.previewTemplate(half.getTemplateId());
        try {
            PageGeometry fullBox = firstPageGeometry(fullPdf);
            PageGeometry halfBox = firstPageGeometry(halfPdf);

            assertThat(fullBox.height())
                    .as("the full sheet is A4 portrait")
                    .isGreaterThan(fullBox.width());
            assertThat(halfBox.width())
                    .as("the half sheet is landscape")
                    .isGreaterThan(halfBox.height());
            assertThat(halfBox.height())
                    .as("the half sheet is shorter than the full sheet")
                    .isLessThan(fullBox.height());
        } finally {
            Files.deleteIfExists(fullPdf);
            Files.deleteIfExists(halfPdf);
        }
    }

    /** The page size as the reader sees it, after any /Rotate the renderer applied. */
    private record PageGeometry(float width, float height) {
    }

    private PageGeometry firstPageGeometry(Path pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf.toFile())) {
            org.apache.pdfbox.pdmodel.PDPage page = document.getPage(0);
            org.apache.pdfbox.pdmodel.common.PDRectangle box = page.getMediaBox();
            boolean sideways = page.getRotation() % 180 != 0;
            return sideways
                    ? new PageGeometry(box.getHeight(), box.getWidth())
                    : new PageGeometry(box.getWidth(), box.getHeight());
        }
    }
}
