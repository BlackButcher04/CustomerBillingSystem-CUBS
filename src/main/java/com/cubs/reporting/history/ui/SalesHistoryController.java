package com.cubs.reporting.history.ui;

import com.cubs.core.error.Errors;
import com.cubs.core.ui.TableFilters;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Dates;
import com.cubs.core.ui.Formats;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.reporting.export.ExcelExporter;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.reporting.history.SalesHistoryFilter;
import com.cubs.reporting.history.SalesHistoryRow;
import com.cubs.reporting.history.SalesHistoryService;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.payment.Payment;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * CUBS_06 View Sales History.
 *
 * <p>Read-only by construction: the screen has no edit or delete action, which is what the rule
 * "the sales history is read-only" requires. The download produces an .xlsx of the filtered
 * record.</p>
 */
@Component
public class SalesHistoryController {

    private static final String ANY_CUSTOMER = "All customers";

    @FXML private DatePicker fromField;
    @FXML private DatePicker toField;
    @FXML private ComboBox<String> customerField;
    @FXML private ComboBox<SalesHistoryFilter.DocumentKind> typeField;
    @FXML private ComboBox<String> statusField;
    @FXML private TableView<SalesHistoryRow> table;
    @FXML private TableColumn<SalesHistoryRow, String> colNumber;
    @FXML private TableColumn<SalesHistoryRow, String> colDate;
    @FXML private TableColumn<SalesHistoryRow, String> colCustomer;
    @FXML private TableColumn<SalesHistoryRow, String> colRef1;
    @FXML private TableColumn<SalesHistoryRow, String> colRef2;
    @FXML private TableColumn<SalesHistoryRow, String> colType;
    @FXML private TableColumn<SalesHistoryRow, String> colDescription;
    @FXML private TableColumn<SalesHistoryRow, String> colTotal;
    @FXML private TableColumn<SalesHistoryRow, String> colStatus;
    @FXML private Label emptyLabel;
    @FXML private Label countLabel;
    @FXML private Label totalLabel;
    @FXML private Button downloadButton;

    private final SalesHistoryService historyService;
    private final CustomerService customerService;
    private final ExcelExporter exporter;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final Errors errors;

    private List<Customer> customers;

    public SalesHistoryController(SalesHistoryService historyService, CustomerService customerService,
                                  ExcelExporter exporter, DocumentPrintService printService,
                                  DocumentPrinter documentPrinter, Errors errors) {
        this.historyService = historyService;
        this.customerService = customerService;
        this.exporter = exporter;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        TableFilters.install(table);
        Dates.apply(fromField);
        Dates.apply(toField);
        bindColumns();
        bindFilters();
        search();
    }

    // ------------------------------------------------------------------ filters

    @FXML
    private void onSearch() {
        search();
    }

    @FXML
    private void onClear() {
        fromField.setValue(null);
        toField.setValue(null);
        customerField.setValue(ANY_CUSTOMER);
        typeField.setValue(SalesHistoryFilter.DocumentKind.ALL);
        statusField.setValue(null);
        search();
    }

    private void bindFilters() {
        customers = customerService.active();
        List<String> choices = new ArrayList<>();
        choices.add(ANY_CUSTOMER);
        customers.forEach(customer -> choices.add(customer.getCustomerName()));
        customerField.setItems(FXCollections.observableArrayList(choices));
        customerField.setValue(ANY_CUSTOMER);

        typeField.setItems(FXCollections.observableArrayList(SalesHistoryFilter.DocumentKind.values()));
        typeField.setConverter(EnumLabels.of(SalesHistoryFilter.DocumentKind::label));
        typeField.setValue(SalesHistoryFilter.DocumentKind.ALL);

        List<String> statuses = new ArrayList<>();
        statuses.add(null);
        for (SalesDocumentStatus status : SalesDocumentStatus.values()) {
            statuses.add(status.name());
        }
        statuses.add(Payment.STATUS_BOUNCED);
        statusField.setItems(FXCollections.observableArrayList(statuses));
        statusField.setConverter(EnumLabels.forName(name ->
                Payment.STATUS_BOUNCED.equals(name)
                        ? Payment.STATUS_BOUNCED
                        : SalesDocumentStatus.valueOf(name).label()));
    }

    private void search() {
        List<SalesHistoryRow> rows = historyService.search(currentFilter());

        TableFilters.setItems(table, rows);
        table.setVisible(!rows.isEmpty());
        table.setManaged(!rows.isEmpty());

        // E-1: the specification's own wording.
        emptyLabel.setVisible(rows.isEmpty());
        emptyLabel.setManaged(rows.isEmpty());

        countLabel.setText(rows.isEmpty() ? "" : rows.size() + (rows.size() == 1 ? " record" : " records"));
        totalLabel.setText(Formats.money(historyService.totalOf(rows)));
        downloadButton.setDisable(rows.isEmpty());
    }

    private SalesHistoryFilter currentFilter() {
        String customer = customerField.getValue();
        Integer customerId = null;
        if (customer != null && !ANY_CUSTOMER.equals(customer)) {
            customerId = customers.stream()
                    .filter(candidate -> candidate.getCustomerName().equals(customer))
                    .map(Customer::getCustomerId)
                    .findFirst()
                    .orElse(null);
        }
        return new SalesHistoryFilter(
                fromField.getValue(),
                toField.getValue(),
                customerId,
                typeField.getValue(),
                statusField.getValue());
    }

    // ------------------------------------------------------------------ export

    @FXML
    private void onPrint() {
        List<SalesHistoryRow> rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        try {
            java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
            printService.printHistory(rows, pdf);
            documentPrinter.print(pdf, owner());
        } catch (IOException failure) {
            Dialogs.error(owner(), "Print", failure.getMessage());
        }
    }

    @FXML
    private void onPreview() {
        List<SalesHistoryRow> rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        try {
            documentPrinter.preview(printService.previewHistory(rows));
        } catch (IOException failure) {
            Dialogs.error(owner(), "Preview", failure.getMessage());
        }
    }
    /** The PDF half of CUBS_06 A-1, rendered through the layout in force (CUBS_14). */
    @FXML
    private void onDownloadPdf() {
        List<SalesHistoryRow> rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the sales record as a PDF");
        chooser.setInitialFileName("sales-history.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }

        try {
            printService.printHistory(rows, target.toPath());
            Dialogs.info(owner(), "Download", "The PDF was saved to\\n" + target.getAbsolutePath());
        } catch (IOException failure) {
            Dialogs.error(owner(), "Download", "The file could not be written: " + failure.getMessage());
        } catch (RuntimeException failure) {
            Dialogs.error(owner(), "Download", errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDownload() {
        List<SalesHistoryRow> rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        if (rows.size() > ExcelExporter.MAX_ROWS) {
            Dialogs.warning(owner(), "Download",
                    "A download may contain at most " + ExcelExporter.MAX_ROWS + " records. Narrow the filter.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the sales record");
        chooser.setInitialFileName("sales-history.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel workbook", "*.xlsx"));

        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }

        try {
            exporter.write(target.toPath(), "Sales history",
                    List.of("Document number", "Date", "Customer", "Ref 1", "Ref 2",
                            "Type", "Description", "Total", "Status"),
                    rows.stream()
                            .map(row -> List.<Object>of(
                                    row.documentNumber(),
                                    Formats.date(row.date()),
                                    row.customer(),
                                    row.ref1(),
                                    row.ref2(),
                                    row.type(),
                                    row.description(),
                                    row.total(),
                                    row.status()))
                            .toList());
            Dialogs.info(owner(), "Download", "The sales record was saved to\n" + target.getAbsolutePath());
        } catch (IOException failure) {
            Dialogs.error(owner(), "Download", "The file could not be written: " + failure.getMessage());
        } catch (RuntimeException failure) {
            Dialogs.error(owner(), "Download", errors.text("error.unexpected"));
        }
    }

    // ------------------------------------------------------------------ table

    private void bindColumns() {
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().documentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(Formats.date(cell.getValue().date())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().customer()));
        colRef1.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().ref1()));
        colRef2.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().ref2()));
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().type()));
        colDescription.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().description()));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(Formats.amount(cell.getValue().total())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().status()));
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
