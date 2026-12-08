package com.cubs.sales.quotation.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.Modals;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.masterdata.customer.ui.CustomerFormController;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.ui.LineRow;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationService;
import com.cubs.sales.transfer.TransferService;
import com.cubs.sales.transfer.ui.TransferController;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.springframework.stereotype.Component;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;

/**
 * CUBS_03 Open Quotation, as a dedicated page.
 *
 * <p>Carries the "add customer immediately" shortcut from CUBS_03 A-1: the plus button opens the
 * customer form as a modal and selects what it returns, so a new customer can be created without
 * leaving the quotation.</p>
 */
@Component
public class QuotationFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label transferLabel;
    @FXML private Label alertLabel;
    @FXML private TextField numberField;
    @FXML private DatePicker dateField;
    @FXML private DatePicker validUntilField;
    @FXML private TextField ref1Field;
    @FXML private TextField ref2Field;
    @FXML private ComboBox<Customer> customerField;
    @FXML private Button addCustomerButton;
    @FXML private TextField customerNameField;
    @FXML private Label customerDetailsLabel;
    @FXML private Label customerHintLabel;

    @FXML private TextField itemDescriptionField;
    @FXML private TextField itemUomField;
    @FXML private TextField itemQuantityField;
    @FXML private TextField itemPriceField;
    @FXML private TableView<LineRow> itemTable;
    @FXML private TableColumn<LineRow, String> colLineNo;
    @FXML private TableColumn<LineRow, String> colItemDescription;
    @FXML private TableColumn<LineRow, String> colItemUom;
    @FXML private TableColumn<LineRow, String> colItemQty;
    @FXML private TableColumn<LineRow, String> colItemPrice;
    @FXML private TableColumn<LineRow, String> colItemTotal;
    @FXML private Label lineCountLabel;
    @FXML private Button addLineButton;
    @FXML private Button removeLineButton;
    @FXML private Label statusLabel;

    @FXML private Label subtotalLabel;
    @FXML private Label taxLabel;
    @FXML private Label totalLabel;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button previewButton;
    @FXML private Button savePdfButton;
    @FXML private Button transferButton;
    @FXML private Button deleteButton;
    @FXML private Button newButton;
    @FXML private Button editButton;
    @FXML private Button cancelButton;
    @FXML private VBox formBody;

    /** False until Edit is pressed: the form opens read-only. */
    private boolean editingMode;

    private final QuotationService quotationService;
    private final CustomerService customerService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Modals modals;
    private final TransferService transferService;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final Errors errors;

    /** Editable rows; converted to ItemInput only when the document is saved. */
    private final ObservableList<LineRow> rows = FXCollections.observableArrayList();
    private Quotation editing;

    public QuotationFormController(QuotationService quotationService, CustomerService customerService,
                                   SessionContext session, SceneRouter router, Modals modals,
                                   TransferService transferService,
                                   DocumentPrintService printService, DocumentPrinter documentPrinter, Errors errors) {
        this.quotationService = quotationService;
        this.customerService = customerService;
        this.session = session;
        this.router = router;
        this.modals = modals;
        this.transferService = transferService;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        customerField.setConverter(customerConverter());
        colLineNo.setCellValueFactory(cell -> new SimpleStringProperty(
                String.valueOf(rows.indexOf(cell.getValue()) + 1)));

        editableText(colItemDescription, "description");
        editableText(colItemQty, "quantity");
        editableText(colItemUom, "uom");
        editableText(colItemPrice, "unitPrice");

        colItemTotal.setCellValueFactory(cell -> cell.getValue().lineTotalBinding());
        colItemTotal.setEditable(false);

        itemTable.setItems(rows);
        itemTable.setEditable(true);

        applyIcons();

        addCustomerButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        customerField.valueProperty().addListener((observable, previous, next) -> showCustomer(next));
    }

    // ------------------------------------------------------------------ loading

    public void startNew() {
        editing = null;
        editingMode = true;
        titleLabel.setText("New quotation");
        subtitleLabel.setText("A quotation may be edited or deleted until it is transferred to cash sales.");
        reloadCustomers();
        customerField.setValue(null);
        numberField.clear();
        numberField.setDisable(false);
        dateField.setValue(null);
        validUntilField.setValue(null);
        ref1Field.clear();
        ref2Field.clear();
        rows.clear();
        addBlankRow();
        customerNameField.clear();
        customerDetailsLabel.setText("");
        if (transferLabel != null) {
            transferLabel.setText("");
        }
        customerHintLabel.setText("");
        updateTotals();
        hideAlert();
        updateActions();
    }

    public void startEdit(Quotation quotation) {
        editing = quotation;
        editingMode = false;
        titleLabel.setText("Quotation " + quotation.getDocumentNumber());
        subtitleLabel.setText("Transferring it creates a cash sale and reduces the remaining quantity.");
        reloadCustomers();
        selectCustomer(quotation.getCustomer());
        numberField.setText(quotation.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(quotation.getDocumentDate());
        validUntilField.setValue(quotation.getValidUntil());
        ref1Field.setText(quotation.getRef1());
        ref2Field.setText(quotation.getRef2());

        rows.setAll(quotation.getItems().stream()
                .map(line -> new LineRow(line.getDescription(), line.getUom(),
                        line.getQuantity(), line.getUnitPrice()))
                .toList());
        // The name on the document is the one it was issued under, which a later rename does not change.
        customerHintLabel.setText("Issued under '" + quotation.displayCustomerName()
                + "'. Renaming the customer later does not change this document.");
        updateTotals();
        hideAlert();
        updateActions();
    }

    private void reloadCustomers() {
        customerField.setItems(FXCollections.observableArrayList(customerService.active()));
    }

    private void selectCustomer(Customer customer) {
        if (customer == null) {
            return;
        }
        customerField.getItems().stream()
                .filter(candidate -> candidate.getCustomerId().equals(customer.getCustomerId()))
                .findFirst()
                .ifPresentOrElse(customerField::setValue, () -> customerField.setValue(customer));
    }

    /** Fills the name and the detail line from the chosen customer. */
    private void showCustomer(Customer customer) {
        if (customer == null) {
            return;
        }
        customerNameField.setText(customer.getCustomerName());
        updateCustomerDetails(customer);
    }

    /** The customer as four labelled lines, so a missing value is visible rather than absent. */
    private void updateCustomerDetails(Customer customer) {
        if (customer == null) {
            customerDetailsLabel.setText("");
            return;
        }
        String gap = System.lineSeparator();
        customerDetailsLabel.setText(
                "Phone: " + orDash(customer.getPhone()) + gap
                        + "E-mail: " + orDash(customer.getEmail()) + gap
                        + "Address: " + orDash(customer.getAddress()) + gap
                        + "Attn: " + orDash(customer.getAttention()));
    }

    private static String orDash(String value) {
        return value == null || value.isBlank() ? "\u2014" : value.trim();
    }
    /** Names the bills this quotation produced, so the reader can follow the trail. */
    private void showTransfers(Quotation quotation) {
        java.util.List<TransferService.Link> links = transferService.transfersOf(quotation.getDocumentId());
        if (links.isEmpty()) {
            transferLabel.setText("Not transferred to a cash sale.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (TransferService.Link link : links) {
            if (text.length() > 0) {
                text.append("  \u00b7  ");
            }
            if (link.cashSaleNumber() == null) {
                text.append("Transferred on ").append(Formats.date(link.transferDate()))
                        .append(" (the bill was created before transfers were numbered)");
            } else {
                text.append("Transferred to ").append(link.cashSaleNumber())
                        .append(" on ").append(Formats.date(link.transferDate()))
                        .append(" for ").append(Formats.money(link.amount()));
            }
        }
        transferLabel.setText(text.toString());
    }
    // ------------------------------------------------------------------ customer shortcut

    /** CUBS_03 A-1: add a customer without leaving the quotation. */
    @FXML
    private void onAddCustomer() {
        Customer[] created = new Customer[1];
        modals.open(owner(), "/fxml/customer-form.fxml", "New customer", (CustomerFormController form) -> {
            form.onSaved(saved -> created[0] = saved);
            form.startNew();
        });
        if (created[0] != null) {
            reloadCustomers();
            selectCustomer(created[0]);
            hideAlert();
        }
    }

    // ------------------------------------------------------------------ lines

    @FXML
    private void onAddItem() {
        hideAlert();
        LineRow row = addBlankRow();
        itemTable.getSelectionModel().select(row);
        itemTable.getFocusModel().focus(rows.indexOf(row), colItemDescription);
        itemTable.edit(rows.indexOf(row), colItemDescription);
    }

    @FXML
    private void onRemoveItem() {
        LineRow selected = itemTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            rows.remove(selected);
            if (rows.isEmpty()) {
                addBlankRow();
            }
            updateTotals();
        }
    }

    /** Icon glyphs, so the toolbars read like the reference screenshots. */
    private void applyIcons() {
        addLineButton.setGraphic(icon("fas-plus"));
        removeLineButton.setGraphic(icon("fas-minus"));

        newButton.setGraphic(icon("fas-file"));
        editButton.setGraphic(icon("fas-pen"));
        cancelButton.setGraphic(icon("fas-undo"));
        saveButton.setGraphic(icon("fas-save"));
        printButton.setGraphic(icon("fas-print"));
        previewButton.setGraphic(icon("fas-eye"));
        savePdfButton.setGraphic(icon("fas-file-pdf"));
        deleteButton.setGraphic(icon("fas-trash"));
    }

    private static javafx.scene.Node icon(String literal) {
        org.kordamp.ikonli.javafx.FontIcon glyph = new org.kordamp.ikonli.javafx.FontIcon(literal);
        glyph.setIconSize(12);
        return glyph;
    }
    // ------------------------------------------------------------------ actions

    /** Read-only until Edit is pressed, which is the behaviour of the reference application. */
    private void applyMode() {
        if (formBody != null) {
            formBody.setDisable(!editingMode);
        }
        boolean mayAdd = session.canAdd(ModuleCode.QUOTATION);
        boolean mayEdit = session.canEdit(ModuleCode.QUOTATION);

        if (newButton != null) {
            newButton.setDisable(!mayAdd);
        }
        if (editButton != null) {
            editButton.setDisable(editingMode || editing == null || !mayEdit
                    || !editing.getStatus().allowsQuotationEdit());
        }
        if (cancelButton != null) {
            cancelButton.setDisable(!editingMode);
        }
        saveButton.setDisable(!editingMode || (editing == null ? !mayAdd : !mayEdit));
    }

    @FXML
    private void onNewDocument() {
        startNew();
    }

    @FXML
    private void onEditDocument() {
        editingMode = true;
        applyMode();
    }

    /** Discards the changes and goes back to reading what is stored. */
    @FXML
    private void onCancelEdit() {
        if (editing == null) {
            onBack();
            return;
        }
        startEdit(quotationService.load(editing.getDocumentId()));
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            QuotationService.Form form = new QuotationService.Form(
                    customerField.getValue() == null ? null : customerField.getValue().getCustomerId(),
                    ref1Field.getText(), ref2Field.getText(), validUntilField.getValue(),
                    numberField.isDisabled() ? null : numberField.getText(),
                    dateField.getValue());

            if (editing == null) {
                quotationService.create(form, itemInputs());
            } else {
                quotationService.update(editing.getDocumentId(), form, itemInputs());
            }
            onBack();
        } catch (IllegalArgumentException badLine) {
            showAlert(badLine.getMessage());
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDelete() {
        if (editing == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Delete quotation",
                "Delete " + editing.getDocumentNumber() + "?\n\n"
                        + "The document leaves the active list; its number and details stay in the audit trail.")) {
            return;
        }
        try {
            quotationService.delete(editing.getDocumentId());
            onBack();
        } catch (IllegalArgumentException badLine) {
            showAlert(badLine.getMessage());
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    /** Straight to the default printer, no file dialog. */
    @FXML
    private void onPrint() {
        if (editing == null) { showAlert("Save the quotation before printing it."); return; }
        try {
            java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
            printService.printQuotation(editing.getDocumentId(), pdf);
            documentPrinter.print(pdf, owner());
        } catch (java.io.IOException failure) {
            showAlert("The document could not be printed: " + failure.getMessage());
        } catch (RuntimeException failure) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    /** Opens the document so it can be read, and printed from the viewer if wanted. */
    @FXML
    private void onPreview() {
        if (editing == null) { showAlert("Save the quotation before printing it."); return; }
        try {
            documentPrinter.preview(printService.previewQuotation(editing.getDocumentId()));
        } catch (java.io.IOException failure) {
            showAlert("The preview could not be shown: " + failure.getMessage());
        } catch (RuntimeException failure) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onPrintPdf() {
        if (editing == null) {
            showAlert("Save the quotation before printing it.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the quotation as a PDF");
        chooser.setInitialFileName(editing.getDocumentNumber() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }
        try {
            printService.printQuotation(editing.getDocumentId(), target.toPath());
            Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
        }
    }

    @FXML
    private void onTransfer() {
        if (editing == null) {
            showAlert("Save the quotation before transferring it.");
            return;
        }
        Quotation fresh = quotationService.load(editing.getDocumentId());
        modals.open(owner(), "/fxml/transfer.fxml", "Transfer to Cash Sales",
                (TransferController controller) -> controller.start(fresh, () -> {
                }));
        startEdit(quotationService.load(editing.getDocumentId()));
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.QUOTATION);
    }

    // ------------------------------------------------------------------ state

    /** One editable column, fed from the row property and written back on commit. */
    private void editableText(TableColumn<LineRow, String> column, String field) {
        column.setCellFactory(javafx.scene.control.cell.TextFieldTableCell.forTableColumn());
        column.setOnEditCommit(event -> {
            LineRow row = event.getRowValue();
            String value = event.getNewValue() == null ? "" : event.getNewValue();
            switch (field) {
                case "description" -> row.descriptionProperty().set(value);
                case "quantity" -> row.quantityProperty().set(value);
                case "uom" -> row.uomProperty().set(value);
                case "unitPrice" -> row.unitPriceProperty().set(value);
                default -> { }
            }
            updateTotals();
        });
    }

    private LineRow addBlankRow() {
        LineRow row = new LineRow();
        rows.add(row);
        return row;
    }

    /** Rows that hold something, converted for the service. */
    private java.util.List<ItemInput> itemInputs() {
        java.util.List<ItemInput> inputs = new java.util.ArrayList<>();
        for (LineRow row : rows) {
            if (!row.isBlank()) {
                inputs.add(row.toItemInput());
            }
        }
        return inputs;
    }

    private void updateTotals() {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (LineRow row : rows) {
            Integer quantity = row.quantityValue();
            BigDecimal price = row.priceValue();
            if (quantity != null && price != null && !row.isBlank()) {
                subtotal = subtotal.add(price.multiply(BigDecimal.valueOf(quantity)));
            }
        }
        subtotalLabel.setText(Formats.money(subtotal));
        // The specification defines no tax rule, so the line is shown and stays at zero.
        taxLabel.setText(Formats.money(BigDecimal.ZERO));
        totalLabel.setText(Formats.money(subtotal));

        if (lineCountLabel != null) {
            int filled = (int) rows.stream().filter(row -> !row.isBlank()).count();
            lineCountLabel.setText(filled + (filled == 1 ? " line" : " lines"));
        }
    }

    private void updateActions() {
        boolean mayAdd = session.canAdd(ModuleCode.QUOTATION);
        boolean mayEdit = session.canEdit(ModuleCode.QUOTATION);

        saveButton.setDisable(editing == null ? !mayAdd : !mayEdit);
        deleteButton.setDisable(editing == null || !mayEdit);
        printButton.setDisable(editing == null);
        transferButton.setDisable(editing == null || !session.canAdd(ModuleCode.CASH_SALES));
        applyMode();
    }

    private StringConverter<Customer> customerConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(Customer customer) {
                return customer == null ? "" : customer.getCustomerName();
            }

            @Override
            public Customer fromString(String text) {
                return null;
            }
        };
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

    private Window owner() {
        return titleLabel.getScene() == null ? null : titleLabel.getScene().getWindow();
    }
}
