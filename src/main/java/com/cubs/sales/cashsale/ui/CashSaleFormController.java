package com.cubs.sales.cashsale.ui;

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
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.ui.LineRow;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.transfer.TransferService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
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

/** CUBS_04 Open Cash Sales, as a dedicated page, with the add-customer shortcut. */
@Component
public class CashSaleFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label transferLabel;
    @FXML private Label alertLabel;
    @FXML private TextField numberField;
    @FXML private DatePicker dateField;
    @FXML private CheckBox cancelledField;
    @FXML private ComboBox<Customer> customerField;
    @FXML private Button addCustomerButton;
    @FXML private TextField customerNameField;
    @FXML private Label customerDetailsLabel;
    @FXML private Label customerHintLabel;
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
    @FXML private Label totalLabel;
    @FXML private Label outstandingLabel;
    @FXML private Label statusLabel;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button previewButton;
    @FXML private Button savePdfButton;
    @FXML private Button deleteButton;
    @FXML private Button newButton;
    @FXML private Button editButton;
    @FXML private Button cancelButton;
    @FXML private VBox formBody;

    /** False until Edit is pressed: the form opens read-only. */
    private boolean editingMode;

    private final CashSaleService cashSaleService;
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
    private CashSale editing;

    public CashSaleFormController(CashSaleService cashSaleService, CustomerService customerService,
                                  SessionContext session, SceneRouter router, Modals modals,
                                  TransferService transferService,
                                  DocumentPrintService printService, DocumentPrinter documentPrinter, Errors errors) {
        this.cashSaleService = cashSaleService;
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

    public void startNew() {
        editing = null;
        editingMode = true;
        titleLabel.setText("New cash sale");
        subtitleLabel.setText("A bill reduces the customer's outstanding balance only once payments are applied.");
        reloadCustomers();
        customerField.setValue(null);
        numberField.clear();
        numberField.setDisable(false);
        dateField.setValue(null);
        rows.clear();
        addBlankRow();
        if (transferLabel != null) {
            transferLabel.setText("");
        }
        customerNameField.clear();
        customerDetailsLabel.setText("");
        customerHintLabel.setText("");
        statusLabel.setText("");
        cancelledField.setSelected(false);
        outstandingLabel.setText(Formats.money(BigDecimal.ZERO));
        updateTotal();
        hideAlert();
        updateActions();
    }

    public void startEdit(CashSale sale) {
        editing = sale;
        editingMode = false;
        titleLabel.setText("Cash sale " + sale.getDocumentNumber());
        subtitleLabel.setText("A bill that a payment has knocked off cannot be deleted, only viewed.");
        reloadCustomers();
        selectCustomer(sale.getCustomer());
        numberField.setText(sale.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(sale.getDocumentDate());
        rows.setAll(sale.getItems().stream()
                .map(line -> new LineRow(line.getDescription(), line.getUom(),
                        line.getQuantity(), line.getUnitPrice()))
                .toList());
        customerHintLabel.setText("Issued under '" + sale.displayCustomerName() + "'.");
        statusLabel.setText("Status " + sale.getStatus().label());
        cancelledField.setSelected(sale.getStatus() == SalesDocumentStatus.CANCELLED);
        updateTotal();
        outstandingLabel.setText(Formats.money(sale.getOutstandingAmount()));
        hideAlert();
        updateActions();
        loadOutstanding();
    }

    private void loadOutstanding() {
        if (editing == null) {
            outstandingLabel.setText(Formats.money(BigDecimal.ZERO));
            return;
        }
        CashSale fresh = cashSaleService.load(editing.getDocumentId());
        outstandingLabel.setText(Formats.money(fresh.getOutstandingAmount()));
        statusLabel.setText("Status " + fresh.getStatus().label());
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
    /** Names the quotation this bill came from, when it was not entered by hand. */
    private void showOrigin(CashSale sale) {
        TransferService.Link origin = transferService.originOf(sale.getDocumentId());
        if (origin == null || origin.quotationNumber() == null) {
            transferLabel.setText("Entered directly as a cash sale.");
            return;
        }
        transferLabel.setText("From quotation " + origin.quotationNumber()
                + ", transferred on " + Formats.date(origin.transferDate())
                + " for " + Formats.money(origin.amount()) + ".");
    }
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
            updateTotal();
        }
    }

    /**
     * Withdraws the bill or puts it back. Cancelling is not deleting: the number was issued, so
     * the document stays in the register and simply stops being offered for payment.
     */
    @FXML
    private void onToggleCancelled() {
        if (editing == null) {
            cancelledField.setSelected(false);
            showAlert("Save the cash sale before cancelling it.");
            return;
        }

        boolean cancelled = cancelledField.isSelected();
        if (cancelled && !Dialogs.confirm(owner(), "Cancel this bill",
                "Mark " + editing.getDocumentNumber() + " as cancelled?\n\n"
                        + "It stays in the register, but is no longer offered for payment and "
                        + "cannot be transferred.")) {
            cancelledField.setSelected(false);
            return;
        }

        try {
            cashSaleService.setCancelled(editing.getDocumentId(), cancelled);
            startEdit(cashSaleService.load(editing.getDocumentId()));
        } catch (CubsException failure) {
            cancelledField.setSelected(!cancelled);
            showAlert(errors.describe(failure));
        }
    }

    /** Read-only until Edit is pressed, which is the behaviour of the reference application. */
    private void applyMode() {
        if (formBody != null) {
            formBody.setDisable(!editingMode);
        }
        boolean mayAdd = session.canAdd(ModuleCode.CASH_SALES);
        boolean mayEdit = session.canEdit(ModuleCode.CASH_SALES);
        boolean cancelled = editing != null && editing.getStatus() == SalesDocumentStatus.CANCELLED;

        if (newButton != null) {
            newButton.setDisable(!mayAdd);
        }
        if (editButton != null) {
            editButton.setDisable(editingMode || editing == null || !mayEdit
                    || !editing.getStatus().allowsCashSaleEdit());
        }
        if (cancelButton != null) {
            cancelButton.setDisable(!editingMode);
        }
        saveButton.setDisable(!editingMode || (editing == null ? !mayAdd : (!mayEdit || cancelled)));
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
        startEdit(cashSaleService.load(editing.getDocumentId()));
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            CashSaleService.Form form = new CashSaleService.Form(
                    customerField.getValue() == null ? null : customerField.getValue().getCustomerId(),
                    numberField.isDisabled() ? null : numberField.getText(),
                    dateField.getValue(),
                    customerNameField.getText());

            if (editing == null) {
                CashSale created = cashSaleService.create(form, itemInputs());

                // POS flow: no "record a payment?" question. The payment form opens over this
                // one, already ticked to the bill just saved.
                modals.open(owner(), "/fxml/payment-form.fxml", "Payment",
                        (com.cubs.sales.payment.ui.PaymentFormController payment) ->
                                payment.startForBill(created.getDocumentId()));

                // Stay on the cash sale, refreshed, rather than dropping the operator on a list.
                startEdit(cashSaleService.load(created.getDocumentId()));
            } else {
                cashSaleService.update(editing.getDocumentId(), form, itemInputs());
                onBack();
            }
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
        if (!Dialogs.confirm(owner(), "Delete cash sale",
                "Delete " + editing.getDocumentNumber() + "?\n\n"
                        + "A cash sale that a payment has knocked off cannot be deleted; it can only be viewed.")) {
            return;
        }
        try {
            cashSaleService.delete(editing.getDocumentId());
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    /** Straight to the default printer, no file dialog. */
    @FXML
    private void onPrint() {
        if (editing == null) { showAlert("Save the cash sale before printing it."); return; }
        try {
            java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
            printService.printCashSale(editing.getDocumentId(), pdf);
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
        if (editing == null) { showAlert("Save the cash sale before printing it."); return; }
        try {
            documentPrinter.preview(printService.previewCashSale(editing.getDocumentId()));
        } catch (java.io.IOException failure) {
            showAlert("The preview could not be shown: " + failure.getMessage());
        } catch (RuntimeException failure) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onPrintPdf() {
        if (editing == null) {
            showAlert("Save the cash sale before printing it.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the cash sale as a PDF");
        chooser.setInitialFileName(editing.getDocumentNumber() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }
        try {
            printService.printCashSale(editing.getDocumentId(), target.toPath());
            Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
        }
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.CASH_SALES);
    }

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
            updateTotal();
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

    private void updateTotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (LineRow row : rows) {
            Integer quantity = row.quantityValue();
            BigDecimal price = row.priceValue();
            if (quantity != null && price != null && !row.isBlank()) {
                total = total.add(price.multiply(BigDecimal.valueOf(quantity)));
            }
        }
        totalLabel.setText(Formats.money(total));
        if (lineCountLabel != null) {
            int filled = (int) rows.stream().filter(row -> !row.isBlank()).count();
            lineCountLabel.setText(filled + (filled == 1 ? " line" : " lines"));
        }
    }

    private void updateActions() {
        boolean mayAdd = session.canAdd(ModuleCode.CASH_SALES);
        boolean mayEdit = session.canEdit(ModuleCode.CASH_SALES);
        boolean cancelled = editing != null && editing.getStatus() == SalesDocumentStatus.CANCELLED;
        saveButton.setDisable(editing == null ? !mayAdd : (!mayEdit || cancelled));
        deleteButton.setDisable(editing == null || !mayEdit);
        printButton.setDisable(editing == null);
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
