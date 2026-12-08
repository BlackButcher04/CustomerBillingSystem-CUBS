package com.cubs.core.print;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.apache.pdfbox.pdmodel.PDDocument;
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

/**
 * Prints and previews a rendered document without involving the operating system's file
 * association.
 *
 * <p>An earlier version handed the PDF to {@code Desktop.print} and relied on whatever program
 * owned {@code .pdf}. On a machine where that program was a note-taking application with no print
 * verb, printing simply failed — and the platform had reported the action as supported, so nothing
 * warned of it. The pages are now rasterised by PDFBox and printed as images through JavaFX, so
 * the result does not depend on the desktop association at all. Preview renders the same way.</p>
 */
@Component
public class DocumentPrinter {

    private static final Logger log = LoggerFactory.getLogger(DocumentPrinter.class);

    /** Resolution for the print raster: sharp without being slow. */
    private static final float PRINT_DPI = 150f;

    /** Resolution for the on-screen preview. */
    private static final float PREVIEW_DPI = 110f;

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
     * Asks which printer to use, then prints. The dialog also offers copies and page range, so
     * this is the path for anything a person is going to hand to somebody else.
     *
     * <p>Cancelling the dialog prints nothing and is not an error.</p>
     *
     * @param owner the window the dialog belongs to, so it cannot hide behind the application
     * @throws IOException when there is no printer, or the document cannot be read
     */
    public void print(Path pdf, javafx.stage.Window owner) throws IOException {
        requireExisting(pdf);

        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            throw new IOException("No printer is installed on this computer. The document is at "
                    + describe(pdf) + " if you want to print it elsewhere.");
        }

        // The user chooses the printer here. A cancel means nothing is printed, not a failure.
        if (!job.showPrintDialog(owner)) {
            job.cancelJob();
            log.info("Printing {} cancelled at the printer dialog", pdf.getFileName());
            return;
        }

        try (PDDocument document = PDDocument.load(pdf.toFile())) {
            PDFRenderer renderer = new PDFRenderer(document);
            PageLayout layout = job.getJobSettings().getPageLayout();
            int pageCount = document.getNumberOfPages();

            for (int page = 0; page < pageCount; page++) {
                Image image = toFxImage(renderer.renderImageWithDPI(page, PRINT_DPI, ImageType.RGB));

                // Scale the page image to the printable area, keeping its proportions.
                double scale = Math.min(
                        layout.getPrintableWidth() / image.getWidth(),
                        layout.getPrintableHeight() / image.getHeight());

                ImageView view = new ImageView(image);
                view.setFitWidth(image.getWidth() * scale);
                view.setFitHeight(image.getHeight() * scale);

                if (!job.printPage(layout, view)) {
                    job.cancelJob();
                    throw new IOException("The printer did not accept page " + (page + 1) + ".");
                }
            }
            job.endJob();
            log.info("Printed {} ({} pages)", pdf.getFileName(), pageCount);
        }
    }

    /**
     * Shows the document inside the application, with a Print button beside it.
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

    private void showPreviewWindow(Path pdf, List<Image> pages) {
        VBox stack = new VBox(12);
        stack.setPadding(new Insets(12));
        for (Image page : pages) {
            ImageView view = new ImageView(page);
            view.setPreserveRatio(true);
            view.setFitWidth(760);
            stack.getChildren().add(view);
        }

        Label heading = new Label(pdf.getFileName().toString());
        heading.setStyle("-fx-font-weight: bold;");
        Label status = new Label();
        status.setWrapText(true);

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

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(8, heading, spacer, print, close);
        actions.setPadding(new Insets(10));

        VBox bottom = new VBox(4, status, actions);
        ScrollPane scroll = new ScrollPane(stack);
        scroll.setFitToWidth(true);

        stage.setScene(new Scene(new BorderPane(scroll, null, null, bottom, null), 820, 900));
        stage.setTitle("Preview - " + pdf.getFileName());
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
