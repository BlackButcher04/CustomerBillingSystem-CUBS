package com.cubs.sales.quotation.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.Modals;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationService;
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
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.io.File;
import java.util.List;

/** CUBS_03 Open Quotation, with the CUBS_13 transfer dialog launched from the row. */
@Component
public class QuotationController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Quotation> table;
    @FXML private TableColumn<Quotation, String> colNumber;
    @FXML private TableColumn<Quotation, String> colDate;
    @FXML private TableColumn<Quotation, String> colCustomer;
    @FXML private TableColumn<Quotation, String> colRef;
    @FXML private TableColumn<Quotation, String> colTotal;
    @FXML private TableColumn<Quotation, String> colStatus;
    @FXML private Button newButton;
    @FXML private Button transferButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Customer> customerField;
    @FXML private TextField ref1Field;
    @FXML private TextField ref2Field;
    @FXML private TextField numberField;
    @FXML private DatePicker dateField;
    @FXML private DatePicker validUntilField;

    @FXML private TextField itemDescriptionField;
    @FXML private TextField itemUomField;
    @FXML private TextField itemQuantityField;
    @FXML private TextField itemPriceField;
    @FXML private TableView<ItemInput> itemTable;
    @FXML private TableColumn<ItemInput, String> colItemDescription;
    @FXML private TableColumn<ItemInput, String> colItemUom;
    @FXML private TableColumn<ItemInput, String> colItemQty;
    @FXML private TableColumn<ItemInput, String> colItemPrice;
    @FXML private TableColumn<ItemInput, String> colItemTotal;
    @FXML private Label totalLabel;

    @FXML private Button saveButton;
    @FXML private Button deleteButton;

    private final QuotationService quotationService;
    private final CustomerService customerService;
    private final SessionContext session;
    private final DocumentPrintService printService;
    private final Errors errors;
    private final Modals modals;

    private final ObservableList<ItemInput> items = FXCollections.observableArrayList();
    private Quotation editing;

    public QuotationController(QuotationService quotationService, CustomerService customerService,
                               SessionContext session, DocumentPrintService printService, Errors errors, Modals modals) {
        this.quotationService = quotationService;
        this.customerService = customerService;
        this.session = session;
        this.printService = printService;
        this.errors = errors;
        this.modals = modals;
    }

    @FXML
    private void initialize() {
        bindTable();
        bindItemTable();

        customerField.setItems(FXCollections.observableArrayList(customerService.active()));
        customerField.setConverter(new StringConverter<>() {
            @Override
            public String toString(Customer customer) {
                return customer == null ? "" : customer.getCustomerName();
            }

            @Override
            public Customer fromString(String text) {
                return null;
            }
        });

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES,
                SalesDocumentStatus.QUOTATION.name(),
                SalesDocumentStatus.PARTIALLY_TRANSFERRED.name(),
                SalesDocumentStatus.TRANSFERRED.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.setConverter(EnumLabels.forName(name -> SalesDocumentStatus.valueOf(name).label()));
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                load(selected);
            }
            updateActions();
        });

        newButton.setDisable(!session.canAdd(ModuleCode.QUOTATION));
        onNew();
        refresh();
    }

    // ------------------------------------------------------------------ list

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        SalesDocumentStatus status = ALL_STATUSES.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null
                : SalesDocumentStatus.valueOf(statusFilter.getValue());

        List<Quotation> found = quotationService.search(searchField.getText(), status, false);
        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " quotation" : " quotations"));
        updateActions();
    }

    private void bindTable() {
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getDocumentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getCustomer().getCustomerName()));
        colRef.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getRef1() == null ? "" : cell.getValue().getRef1()));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().getTotalAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getStatus().label()));
    }

    // ------------------------------------------------------------------ form

    @FXML
    private void onNew() {
        table.getSelectionModel().clearSelection();
        editing = null;
        formTitle.setText("New quotation");
        customerField.setValue(null);
        ref1Field.clear();
        ref2Field.clear();
        numberField.clear();
        numberField.setDisable(false);
        dateField.setValue(null);
        validUntilField.setValue(null);
        items.clear();
        updateTotal();
        hideAlert();
        updateActions();
    }

    private void load(Quotation quotation) {
        editing = quotation;
        formTitle.setText("Quotation " + quotation.getDocumentNumber());
        customerField.setValue(quotation.getCustomer());
        ref1Field.setText(quotation.getRef1());
        ref2Field.setText(quotation.getRef2());
        numberField.setText(quotation.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(quotation.getDocumentDate());
        validUntilField.setValue(quotation.getValidUntil());

        items.setAll(quotation.getItems().stream()
                .map(line -> new ItemInput(line.getDescription(), line.getUom(),
                        line.getQuantity(), line.getUnitPrice()))
                .toList());
        updateTotal();
        hideAlert();
        updateActions();
    }

    @FXML
    private void onAddItem() {
        hideAlert();
        try {
            Integer quantity = Integer.valueOf(itemQuantityField.getText().trim());
            BigDecimal price = new BigDecimal(itemPriceField.getText().trim());
            items.add(new ItemInput(itemDescriptionField.getText(), itemUomField.getText(), quantity, price));

            itemDescriptionField.clear();
            itemQuantityField.clear();
            itemPriceField.clear();
            itemDescriptionField.requestFocus();
            updateTotal();
        } catch (NumberFormatException notANumber) {
            showAlert("Enter a whole quantity and a price such as 12.50.");
        }
    }

    @FXML
    private void onRemoveItem() {
        ItemInput selected = itemTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            items.remove(selected);
            updateTotal();
        }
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
                quotationService.create(form, List.copyOf(items));
            } else {
                quotationService.update(editing.getDocumentId(), form, List.copyOf(items));
            }
            onNew();
            refresh();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDelete() {
        Quotation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Delete quotation",
                "Delete " + selected.getDocumentNumber() + "?\n\n"
                        + "The document leaves the active list; its number and details stay in the "
                        + "audit trail.")) {
            return;
        }
        try {
            quotationService.delete(selected.getDocumentId());
            onNew();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Delete quotation", errors.describe(failure));
        }
    }

    @FXML
    private void onTransfer() {
        Quotation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Quotation fresh = quotationService.load(selected.getDocumentId());
        modals.open(owner(), "/fxml/transfer.fxml", "Transfer to Cash Sales",
                (TransferController controller) -> controller.start(fresh, this::refresh));
        refresh();
    }

    // ------------------------------------------------------------------ state

    private void bindItemTable() {
        colItemDescription.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().description()));
        colItemUom.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().uom()));
        colItemQty.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.quantity(cell.getValue().quantity())));
        colItemPrice.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().unitPrice())));
        colItemTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(lineTotal(cell.getValue()))));
        itemTable.setItems(items);
    }

    private BigDecimal lineTotal(ItemInput item) {
        if (item.quantity() == null || item.unitPrice() == null) {
            return BigDecimal.ZERO;
        }
        return item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
    }

    private void updateTotal() {
        BigDecimal total = items.stream()
                .map(this::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        totalLabel.setText(Formats.money(total));
    }

    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        boolean mayEdit = session.canEdit(ModuleCode.QUOTATION);

        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.QUOTATION)
                : !mayEdit);
        deleteButton.setDisable(!hasSelection || !mayEdit);
        transferButton.setDisable(!hasSelection || !session.canAdd(ModuleCode.CASH_SALES));
    }


    /** Prints this document with the layout in force (CUBS_14) and opens the PDF. */
    @FXML
    private void onPrintPdf() {
        Quotation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the document as a PDF");
        chooser.setInitialFileName("document.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }
        try {
            printService.printQuotation(selected.getDocumentId(), target.toPath());
            Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
        } catch (RuntimeException failure) {
            Dialogs.error(owner(), "Print", errors.text("error.unexpected"));
        }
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
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
