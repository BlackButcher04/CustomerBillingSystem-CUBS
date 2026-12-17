package com.cubs.core.print;

import com.cubs.core.print.ui.PrintDialogController;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.Modals;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Prints and previews a rendered document without involving the operating system's file
 * association.
 *
 * <p>An earlier version handed the PDF to {@code Desktop.print} and relied on whatever program
 * owned {@code .pdf}. On a machine where that program was a note-taking application with no print
 * verb, printing simply failed — and the platform had reported the action as supported, so nothing
 * warned of it. The pages are now rasterised by PDFBox and printed as images through JavaFX, so
 * the result does not depend on the desktop association at all. Preview renders the same way.</p>
 *
 * <p>Printing asks through {@link PrintDialogController} rather than the platform dialog, and sets
 * the paper from the document's own page size. Both were defects in the field: the platform dialog
 * opened blank under a virtual printer and froze the application behind it, and because CUBS never
 * named a paper, an A4 bill was silently shrunk to fit whatever stock the printer held.</p>
 */
@Component
public class DocumentPrinter {

    private static final Logger log = LoggerFactory.getLogger(DocumentPrinter.class);

    /** Resolution for the print raster: sharp without being slow. */
    private static final float PRINT_DPI = 150f;

    /**
     * Resolution for the on-screen preview.
     *
     * <p>The same as the print raster, because the window it is drawn in is now a full screen:
     * at 110 dpi an A4 page is about 910 px wide and had to be magnified, which looks soft.</p>
     */
    private static final float PREVIEW_DPI = 150f;

    /** What 100% zoom means: the page drawn at its own size, one PDF point on one screen pixel. */
    private static final double SCREEN_DPI = 96;

    private static final double POINTS_PER_MM = 72 / 25.4;

    /** How far a paper may differ from the document and still count as the same size. */
    private static final double PAPER_TOLERANCE_POINTS = 3;

    private final Modals modals;

    public DocumentPrinter(Modals modals) {
        this.modals = modals;
    }

    /**
     * How a page will be placed on the chosen paper.
     *
     * @param scale  1.0 when the paper is the document's own size, otherwise the fit factor
     * @param exact  true when the paper matches the document, so nothing is rescaled
     * @param fits   true when the document fits the printer's printable area at actual size
     */
    public record Plan(double scale, boolean exact, boolean fits) {
    }

    /** True when a printer is available to send a job to. */
    public boolean canPrint() {
        try {
            return PrinterJob.createPrinterJob() != null;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Prints to the default printer without asking, for callers with no window to own a dialog. */
    public void print(Path pdf) throws IOException {
        print(pdf, null);
    }

    /**
     * Asks which printer, paper and how many copies, then prints at the document's own size.
     *
     * <p>The paper is taken from the PDF's page box, so an A4 quotation is requested on A4 stock
     * rather than inheriting whatever the printer happened to be set to. When the printer has no
     * such paper the page is fitted, and the operator is told the factor rather than left to
     * discover it with a ruler.</p>
     *
     * @param owner the window the dialog belongs to, so it cannot hide behind the application
     * @throws IOException when no printer exists, or the document cannot be read or accepted
     */
    public void print(Path pdf, javafx.stage.Window owner) throws IOException {
        requireExisting(pdf);

        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            throw new IOException("No printer is installed on this computer. The document is at "
                    + describe(pdf) + " if you want to print it elsewhere.");
        }

        try (PDDocument document = PDDocument.load(pdf.toFile())) {
            // The page's rotation counts: the half-page layouts store A5 and rotate it, so the
            // box alone would describe a portrait sheet for a landscape bill.
            PDPage firstPage = document.getPage(0);
            PDRectangle box = firstPage.getMediaBox();
            double documentWidth = box.getWidth();
            double documentHeight = box.getHeight();
            int rotation = ((firstPage.getRotation() % 360) + 360) % 360;
            if (rotation == 90 || rotation == 270) {
                double swap = documentWidth;
                documentWidth = documentHeight;
                documentHeight = swap;
            }

            PrintDialogController.Selection choice = ask(owner, pdf.getFileName().toString(),
                    documentWidth, documentHeight);
            if (choice == null) {
                job.cancelJob();
                log.info("Printing {} cancelled at the print dialog", pdf.getFileName());
                return;
            }

            Printer target = choice.printer() != null ? choice.printer() : job.getPrinter();
            if (target != null) {
                job.setPrinter(target);
            }

            Paper paper = choice.paper() != null
                    ? choice.paper()
                    : job.getJobSettings().getPageLayout().getPaper();
            PageOrientation orientation = documentWidth > documentHeight
                    ? PageOrientation.LANDSCAPE
                    : PageOrientation.PORTRAIT;

            // The paper is asked for by size, not inherited from whatever the printer was set to.
            PageLayout layout = target != null
                    ? target.createPageLayout(paper, orientation, Printer.MarginType.HARDWARE_MINIMUM)
                    : job.getJobSettings().getPageLayout();
            job.getJobSettings().setPageLayout(layout);
            job.getJobSettings().setCopies(Math.max(1, choice.copies()));

            Plan plan = plan(documentWidth, documentHeight, layout);
            log.info("Printing {} on {} ({}), {} page(s), scale {}",
                    pdf.getFileName(), choice.printer() == null ? "default printer" : choice.printer().getName(),
                    describePaper(paper), document.getNumberOfPages(),
                    String.format(Locale.ROOT, "%.3f", plan.scale()));

            PDFRenderer renderer = new PDFRenderer(document);
            int pageCount = document.getNumberOfPages();
            for (int page = 0; page < pageCount; page++) {
                Image image = toFxImage(renderer.renderImageWithDPI(page, PRINT_DPI, ImageType.RGB));

                ImageView view = new ImageView(image);
                view.setFitWidth(documentWidth * plan.scale());
                view.setFitHeight(documentHeight * plan.scale());
                place(view, plan, layout.getLeftMargin(), layout.getTopMargin());

                if (!job.printPage(layout, view)) {
                    job.cancelJob();
                    throw new IOException("The printer did not accept page " + (page + 1) + ".");
                }
            }
            job.endJob();
            log.info("Printed {} ({} pages)", pdf.getFileName(), pageCount);

            report(owner, choice, paper, plan, documentWidth, documentHeight);
        } finally {
            // Printing a document is the end of that temporary file's life.
            deleteTemporary(pdf, "cubs-print-");
        }
    }

    private PrintDialogController.Selection ask(javafx.stage.Window owner, String documentName,
                                                double widthPt, double heightPt) {
        try {
            PrintDialogController dialogue = modals.open(owner, "/fxml/print-dialog.fxml", "Print",
                    (PrintDialogController controller) -> controller.start(documentName, widthPt, heightPt));
            return dialogue == null ? null : dialogue.selection();
        } catch (RuntimeException failure) {
            throw new IllegalStateException(
                    "The print dialog could not be shown: " + failure.getMessage(), failure);
        }
    }

    /** Tells the operator where it went, at what size, so a wrong result is explainable. */
    private void report(javafx.stage.Window owner, PrintDialogController.Selection choice,
                        Paper paper, Plan plan, double documentWidth, double documentHeight) {
        String printer = choice.printer() == null ? "the default printer" : choice.printer().getName();
        StringBuilder message = new StringBuilder();
        message.append("Sent to ").append(printer)
                .append(" on ").append(describePaper(paper)).append('.');

        if (plan.exact()) {
            message.append("\nPrinted at actual size.");
            if (!plan.fits()) {
                message.append("\nThis printer cannot reach the outer edge of that paper, so the last "
                        + "few millimetres are its own hardware margin.");
            }
        } else {
            message.append(String.format(Locale.ROOT,
                    "%nThe document is %s x %s mm, so the page was fitted to %.0f%% to sit on that paper.",
                    round(documentWidth / POINTS_PER_MM), round(documentHeight / POINTS_PER_MM),
                    plan.scale() * 100));
        }

        Dialogs.info(owner, "Print", message.toString());
    }

    /**
     * Decides how the page sits on the paper.
     *
     * <p>When the paper is the document's own size nothing is rescaled — the page prints at actual
     * size, which is what keeps the printed margins equal to the ones the layout chose. Only an
     * actual paper mismatch causes a fit, and the caller reports it.</p>
     */
    public static Plan plan(double documentWidth, double documentHeight, PageLayout layout) {
        // PageLayout reports the paper it was built from, so the orientation has to be applied to
        // get the size the page is actually laid out on.
        double paperWidth = layout.getPaper().getWidth();
        double paperHeight = layout.getPaper().getHeight();
        if (layout.getPageOrientation() == PageOrientation.LANDSCAPE) {
            double swap = paperWidth;
            paperWidth = paperHeight;
            paperHeight = swap;
        }
        return plan(documentWidth, documentHeight, paperWidth, paperHeight,
                layout.getPrintableWidth(), layout.getPrintableHeight());
    }

    static void place(ImageView view, Plan plan, double leftMargin, double topMargin) {
        // JavaFX's print origin is the printable area's top-left, not the paper edge.
        view.setX(plan.exact() ? -leftMargin : 0);
        view.setY(plan.exact() ? -topMargin : 0);
    }

    /** The same arithmetic with plain numbers, so it can be tested without a printer. */
    public static Plan plan(double documentWidth, double documentHeight,
                            double paperWidth, double paperHeight,
                            double printableWidth, double printableHeight) {
        boolean exact = Math.abs(documentWidth - paperWidth) <= PAPER_TOLERANCE_POINTS
                && Math.abs(documentHeight - paperHeight) <= PAPER_TOLERANCE_POINTS;

        boolean fits = documentWidth <= printableWidth + 0.5
                && documentHeight <= printableHeight + 0.5;

        if (exact) {
            return new Plan(1.0, true, fits);
        }

        double scale = Math.min(1.0, Math.min(
                printableWidth / documentWidth,
                printableHeight / documentHeight));
        return new Plan(scale, false, fits);
    }

    /**
     * The paper on this printer that matches the document, or null when it offers none.
     *
     * <p>Compared on the short and long side, so an A5 document is found on A5 paper whether the
     * printer lists it portrait or landscape.</p>
     */
    public static Paper paperFor(Printer printer, double documentWidth, double documentHeight) {
        if (printer == null) {
            return null;
        }
        double shortSide = Math.min(documentWidth, documentHeight);
        double longSide = Math.max(documentWidth, documentHeight);

        for (Paper paper : printer.getPrinterAttributes().getSupportedPapers()) {
            double paperShort = Math.min(paper.getWidth(), paper.getHeight());
            double paperLong = Math.max(paper.getWidth(), paper.getHeight());
            if (Math.abs(paperShort - shortSide) <= PAPER_TOLERANCE_POINTS
                    && Math.abs(paperLong - longSide) <= PAPER_TOLERANCE_POINTS) {
                return paper;
            }
        }
        return null;
    }

    /** "A4 (210 x 297 mm)", for a dialog or a log line. */
    public static String describePaper(Paper paper) {
        if (paper == null) {
            return "the printer's paper";
        }
        return String.format(Locale.ROOT, "%s (%s x %s mm)", paper.getName(),
                round(paper.getWidth() / POINTS_PER_MM), round(paper.getHeight() / POINTS_PER_MM));
    }

    private static String round(double millimetres) {
        return String.format(Locale.ROOT, "%.0f", millimetres);
    }

    /**
     * Shows the document inside the application, with a Print button beside it.
     *
     * <p>The window opens filling the screen: a bill is read at arm's length, and the fixed
     * 820x900 window it used to open in made the operator scroll a document that could have been
     * seen whole. The page is drawn at 100% — the size the paper would be on screen — and can be
     * reduced to 25, 50 or 75% to see more of it at once. Esc closes the window.</p>
     *
     * @throws IOException when the document cannot be read
     */
    public void preview(Path pdf) throws IOException {
        requireExisting(pdf);
        List<Image> pages = renderPages(pdf);

        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showPreviewWindow(pdf, pages));
            return;
        }
        showPreviewWindow(pdf, pages);
    }

    /** The zoom levels the preview offers, in percent. */
    private static final List<Integer> ZOOM_LEVELS = List.of(25, 50, 75, 100);

    /** A rendered page, with the width it has at 100% — the paper's own size on screen. */
    private record PageView(ImageView view, double widthAtFullSize) {
    }

    private void showPreviewWindow(Path pdf, List<Image> pages) {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);

        VBox stack = new VBox(12);
        stack.setPadding(new Insets(12));
        stack.setAlignment(Pos.TOP_CENTER);

        List<PageView> pageViews = new ArrayList<>();
        for (int index = 0; index < pages.size(); index++) {
            Image page = pages.get(index);
            ImageView view = new ImageView(page);
            view.setPreserveRatio(true);
            view.setId("previewPage" + index);
            // 100% means the page at the size its own paper would be: one PDF point on one pixel.
            double widthAtFullSize = page.getWidth() * SCREEN_DPI / PREVIEW_DPI;
            view.setFitWidth(widthAtFullSize);
            pageViews.add(new PageView(view, widthAtFullSize));
            stack.getChildren().add(view);
        }
        scroll.setContent(stack);

        Label status = new Label();
        status.setWrapText(true);

        ComboBox<Integer> zoom = new ComboBox<>(FXCollections.observableArrayList(ZOOM_LEVELS));
        zoom.setId("zoomBox");
        zoom.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer percent) {
                return percent == null ? "" : percent + "%";
            }

            @Override
            public Integer fromString(String text) {
                return null;
            }
        });
        zoom.valueProperty().addListener((observable, previous, next) -> {
            if (next != null) {
                pageViews.forEach(page -> page.view().setFitWidth(page.widthAtFullSize() * next / 100.0));
            }
        });
        zoom.setValue(100);

        Button print = new Button("Print");
        Button close = new Button("Close");

        Stage stage = new Stage();
        print.setOnAction(event -> {
            status.setText("Printing...");
            try {
                print(pdf, stage);
                status.setText("Sent to the printer.");
            } catch (IOException failure) {
                status.setText(failure.getMessage());
            }
        });
        close.setOnAction(event -> stage.close());
        // Closing the preview ends that temporary file's life too.
        stage.setOnHidden(event -> deleteTemporary(pdf, "cubs-preview-"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        // The file behind this is the temporary render, so its name would only confuse: the page
        // itself says which document it is.
        HBox actions = new HBox(8, new Label("Zoom"), zoom, spacer, print, close);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.setPadding(new Insets(10));

        VBox bottom = new VBox(4, status, actions);

        Scene scene = new Scene(new BorderPane(scroll, null, null, bottom, null), 900, 900);
        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });

        stage.setScene(scene);
        stage.setTitle("Print preview");
        stage.setMaximized(true);
        stage.show();
    }

    private List<Image> renderPages(Path pdf) throws IOException {
        List<Image> pages = new ArrayList<>();
        try (PDDocument document = PDDocument.load(pdf.toFile())) {
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                pages.add(toFxImage(renderer.renderImageWithDPI(page, PREVIEW_DPI, ImageType.RGB)));
            }
        }
        if (pages.isEmpty()) {
            throw new IOException("The document has no pages to show.");
        }
        return pages;
    }

    /**
     * Removes a temporary file the caller created, and nothing else.
     *
     * <p>The prefix is checked so a document the operator saved deliberately is never touched.</p>
     */
    private static void deleteTemporary(Path pdf, String prefix) {
        if (pdf == null) {
            return;
        }
        Path name = pdf.getFileName();
        if (name == null || !name.toString().startsWith(prefix)) {
            return;
        }
        try {
            Files.deleteIfExists(pdf);
        } catch (IOException leftBehind) {
            log.debug("Could not delete the temporary PDF {}", pdf, leftBehind);
        }
    }

    /** BufferedImage to JavaFX image without the javafx.swing module, which is not bundled. */
    private static Image toFxImage(BufferedImage buffered) {
        int width = buffered.getWidth();
        int height = buffered.getHeight();
        int[] pixels = buffered.getRGB(0, 0, width, height, null, 0, width);

        WritableImage image = new WritableImage(width, height);
        image.getPixelWriter().setPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return image;
    }

    /** The file, for a message that tells the operator where the document went. */
    public static String describe(Path pdf) {
        return pdf.toFile().getAbsolutePath();
    }

    private void requireExisting(Path pdf) throws IOException {
        if (pdf == null || !Files.exists(pdf)) {
            throw new IOException("The document was not produced, so nothing could be printed.");
        }
    }
}
