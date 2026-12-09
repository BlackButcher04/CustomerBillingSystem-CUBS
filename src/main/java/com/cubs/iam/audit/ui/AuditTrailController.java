package com.cubs.iam.audit.ui;

import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.Dates;
import com.cubs.core.ui.Formats;
import com.cubs.reporting.export.ExcelExporter;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditFilter;
import com.cubs.iam.audit.AuditLabels;
import com.cubs.iam.audit.AuditQueryService;
import com.cubs.iam.audit.AuditTrail;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.List;

/**
 * CUBS_12 View Audit Trail.
 *
 * <p>Read-only throughout: there is no edit or delete action on this screen, matching the rule
 * that no user may change a recorded action. It offers the same two exports as the sales
 * history: an Excel workbook through the shared writer, and a PDF through the OpenPDF
 * layout engine.</p>
 */
@Component
public class AuditTrailController {

    private static final String ANY_MODULE = "All modules";
    private static final String ANY_ACTION = "All actions";

    @FXML private TextField usernameField;
    @FXML private ComboBox<String> moduleField;
    @FXML private ComboBox<String> actionField;
    @FXML private DatePicker fromField;
    @FXML private DatePicker toField;

    @FXML private TableView<AuditTrail> table;
    @FXML private TableColumn<AuditTrail, String> colWhen;
    @FXML private TableColumn<AuditTrail, String> colUser;
    @FXML private TableColumn<AuditTrail, String> colRole;
    @FXML private TableColumn<AuditTrail, String> colModule;
    @FXML private TableColumn<AuditTrail, String> colAction;
    @FXML private TableColumn<AuditTrail, String> colDocument;
    @FXML private TableColumn<AuditTrail, String> colDescription;

    @FXML private Label emptyLabel;
    @FXML private Label countLabel;

    private final AuditQueryService auditQuery;
    private final ExcelExporter exporter;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final Errors errors;

    public AuditTrailController(AuditQueryService auditQuery, ExcelExporter exporter,
                                DocumentPrintService printService, DocumentPrinter documentPrinter,
                                Errors errors) {
        this.auditQuery = auditQuery;
        this.exporter = exporter;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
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
        usernameField.clear();
        moduleField.setValue(ANY_MODULE);
        actionField.setValue(ANY_ACTION);
        fromField.setValue(null);
        toField.setValue(null);
        search();
    }

    @FXML
    private void onPrint() {
        var rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        try {
            java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
            printService.printAuditTrail(rows, pdf);
            documentPrinter.print(pdf, owner());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Print", failure.getMessage());
        }
    }

    @FXML
    private void onPreview() {
        var rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        try {
            documentPrinter.preview(printService.previewAuditTrail(rows));
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Preview", failure.getMessage());
        }
    }
    /** CUBS_12 A-1, PDF half. The trail is tabular, so it prints through the same engine. */
    @FXML
    private void onDownloadPdf() {
        var rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the audit trail as a PDF");
        chooser.setInitialFileName("audit-trail.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }
        try {
            printService.printAuditTrail(rows, target.toPath());
            Dialogs.info(owner(), "Download", "The PDF was saved to\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Download", "The file could not be written: " + failure.getMessage());
        } catch (RuntimeException failure) {
            Dialogs.error(owner(), "Download", errors.text("error.unexpected"));
        }
    }

    /** CUBS_12 A-1: download the filtered record, at most 5,000 rows. */
    @FXML
    private void onDownload() {
        var rows = table.getItems();
        if (rows.isEmpty()) {
            return;
        }
        if (rows.size() > ExcelExporter.MAX_ROWS) {
            Dialogs.warning(owner(), "Download",
                    "A download may contain at most " + ExcelExporter.MAX_ROWS + " records. Narrow the filter.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the audit trail");
        chooser.setInitialFileName("audit-trail.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel workbook", "*.xlsx"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }

        try {
            exporter.write(target.toPath(), "Audit trail",
                    java.util.List.of("Date and time", "User", "Role", "Module", "Action", "Document no.", "Description"),
                    rows.stream()
                            .map(row -> java.util.List.<Object>of(
                                    Formats.dateTime(row.getActionTimestamp()),
                                    row.getActorUsername() == null ? "" : row.getActorUsername(),
                                    AuditLabels.role(row.getRoleCode()),
                                    AuditLabels.module(row.getModuleCode()),
                                    AuditLabels.action(row.getActionType()),
                                    row.getDocumentNumber() == null ? "" : row.getDocumentNumber(),
                                    row.getDescription() == null ? "" : row.getDescription()))
                            .toList());
            Dialogs.info(owner(), "Download", "The audit trail was saved to\\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Download", "The file could not be written: " + failure.getMessage());
        }
    }

    private void search() {
        AuditFilter filter = currentFilter();
        List<AuditTrail> rows = auditQuery.search(filter);

        table.setItems(FXCollections.observableArrayList(rows));
        table.setVisible(!rows.isEmpty());
        table.setManaged(!rows.isEmpty());

        // E-1: the specification's own wording when the filter matches nothing.
        emptyLabel.setVisible(rows.isEmpty());
        emptyLabel.setManaged(rows.isEmpty());

        countLabel.setText(rows.isEmpty()
                ? ""
                : rows.size() + (rows.size() == 1 ? " record" : " records"));
    }

    private AuditFilter currentFilter() {
        String module = moduleField.getValue();
        String action = actionField.getValue();

        return new AuditFilter(
                usernameField.getText(),
                ANY_MODULE.equals(module) || module == null ? null : ModuleCode.valueOf(module),
                ANY_ACTION.equals(action) || action == null ? null : AuditAction.valueOf(action),
                fromField.getValue(),
                toField.getValue());
    }

    private void bindFilters() {
        List<String> modules = new java.util.ArrayList<>();
        modules.add(ANY_MODULE);
        for (ModuleCode module : ModuleCode.values()) {
            modules.add(module.name());
        }
        moduleField.setItems(FXCollections.observableArrayList(modules));
        moduleField.setValue(ANY_MODULE);

        List<String> actions = new java.util.ArrayList<>();
        actions.add(ANY_ACTION);
        for (AuditAction action : AuditAction.values()) {
            actions.add(action.name());
        }
        actionField.setItems(FXCollections.observableArrayList(actions));
        actionField.setValue(ANY_ACTION);
    }

    private void bindColumns() {
        colWhen.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.dateTime(cell.getValue().getActionTimestamp())));
        colUser.setCellValueFactory(cell -> new SimpleStringProperty(
                nullToEmpty(cell.getValue().getActorUsername())));
        colRole.setCellValueFactory(cell -> new SimpleStringProperty(
                AuditLabels.role(cell.getValue().getRoleCode())));
        colModule.setCellValueFactory(cell -> new SimpleStringProperty(
                AuditLabels.module(cell.getValue().getModuleCode())));
        colAction.setCellValueFactory(cell -> new SimpleStringProperty(
                AuditLabels.action(cell.getValue().getActionType())));
        colDocument.setCellValueFactory(cell -> new SimpleStringProperty(
                nullToEmpty(cell.getValue().getDocumentNumber())));
        colDescription.setCellValueFactory(cell -> new SimpleStringProperty(
                nullToEmpty(cell.getValue().getDescription())));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private javafx.stage.Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
