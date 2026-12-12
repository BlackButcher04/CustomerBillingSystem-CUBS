package com.cubs.core.print.ui;

import com.cubs.core.print.DocumentPrinter;
import com.cubs.core.ui.ModalController;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Chooses the printer, the paper and the number of copies before a document is printed.
 *
 * <p>This replaces {@code PrinterJob.showPrintDialog}. The native dialog could not be relied on:
 * on a machine whose default printer was a virtual driver it opened as an empty window that held
 * the application modal, so every click only produced the Windows warning sound. It also gave CUBS
 * no say in the paper, which is how an A4 document came to be printed at 77 % on Letter stock.</p>
 */
@Component
public class PrintDialogController implements ModalController {

    /** What the operator chose. Null paper means "whatever the chosen printer is set to". */
    public record Selection(Printer printer, Paper paper, int copies) {
    }

    @FXML private Label documentLabel;
    @FXML private Label sizeLabel;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Printer> printerField;
    @FXML private ComboBox<Paper> paperField;
    @FXML private Spinner<Integer> copiesField;
    @FXML private Button printButton;

    private Stage stage;
    private Selection selection;
    private double documentWidth;
    private double documentHeight;

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    /** What the operator closed the dialog with, or null when they cancelled. */
    public Selection selection() {
        return selection;
    }

    public void start(String documentName, double widthPt, double heightPt) {
        this.documentWidth = widthPt;
        this.documentHeight = heightPt;

        documentLabel.setText(documentName);
        sizeLabel.setText("The document is " + millimetres(widthPt) + " x " + millimetres(heightPt)
                + " mm. The paper below is what it will be printed on.");

        List<Printer> printers = new ArrayList<>(Printer.getAllPrinters());
        printers.sort(Comparator.comparing(Printer::getName));
        printerField.setItems(FXCollections.observableArrayList(printers));
        printerField.setConverter(new StringConverter<>() {
            @Override
            public String toString(Printer printer) {
                return printer == null ? "" : printer.getName();
            }

            @Override
            public Printer fromString(String text) {
                return null;
            }
        });

        Printer start = Printer.getDefaultPrinter();
        if (start == null || !printers.contains(start)) {
            start = printers.isEmpty() ? null : printers.get(0);
        }
        printerField.setValue(start);

        copiesField.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 99, 1));

        printerField.valueProperty().addListener((observable, previous, next) -> reloadPapers(next));
        reloadPapers(start);

        printButton.setDisable(start == null);
        if (printers.isEmpty()) {
            showAlert("No printer is installed on this computer, so nothing can be printed. "
                    + "Use Save PDF and print the file elsewhere.");
        }
    }

    private void reloadPapers(Printer printer) {
        if (printer == null) {
            paperField.setItems(FXCollections.observableArrayList());
            printButton.setDisable(true);
            return;
        }

        List<Paper> papers = new ArrayList<>(printer.getPrinterAttributes().getSupportedPapers());
        papers.sort(Comparator.comparingDouble(Paper::getWidth).thenComparingDouble(Paper::getHeight));
        paperField.setItems(FXCollections.observableArrayList(papers));
        paperField.setConverter(new StringConverter<>() {
            @Override
            public String toString(Paper paper) {
                return paper == null ? "" : DocumentPrinter.describePaper(paper);
            }

            @Override
            public Paper fromString(String text) {
                return null;
            }
        });

        Paper matching = DocumentPrinter.paperFor(printer, documentWidth, documentHeight);
        if (matching != null) {
            paperField.setValue(matching);
            hideAlert();
        } else if (!papers.isEmpty()) {
            paperField.setValue(papers.get(0));
            showAlert("This printer offers no paper the size of the document, so it will be scaled "
                    + "to fit " + DocumentPrinter.describePaper(papers.get(0)) + ".");
        }
        printButton.setDisable(false);
    }

    @FXML
    private void onPrint() {
        Printer printer = printerField.getValue();
        if (printer == null) {
            showAlert("Choose a printer first.");
            return;
        }
        int copies = copiesField.getValue() == null ? 1 : copiesField.getValue();
        selection = new Selection(printer, paperField.getValue(), Math.max(1, copies));
        if (stage != null) {
            stage.close();
        }
    }

    @FXML
    private void onCancel() {
        selection = null;
        if (stage != null) {
            stage.close();
        }
    }

    private static String millimetres(double points) {
        return String.format(Locale.ROOT, "%.0f", points * 25.4 / 72);
    }

    private void showAlert(String message) {
        alertLabel.setText(message);
        alertLabel.setVisible(true);
        alertLabel.setManaged(true);
    }

    private void hideAlert() {
        alertLabel.setVisible(false);
        alertLabel.setManaged(false);
        alertLabel.setText("");
    }
}
