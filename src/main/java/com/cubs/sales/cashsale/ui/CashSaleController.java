package com.cubs.sales.cashsale.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Formats;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.document.SalesDocumentStatus;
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

/** CUBS_04 Open Cash Sales. */
@Component
public class CashSaleController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<CashSale> table;
    @FXML private TableColumn<CashSale, String> colNumber;
    @FXML private TableColumn<CashSale, String> colDate;
    @FXML private TableColumn<CashSale, String> colCustomer;
    @FXML private TableColumn<CashSale, String> colTotal;
    @FXML private TableColumn<CashSale, String> colOutstanding;
    @FXML private TableColumn<CashSale, String> colStatus;
    @FXML private Button newButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Customer> customerField;
    @FXML private TextField numberField;
    @FXML private DatePicker dateField;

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

    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final SessionContext session;
    private final DocumentPrintService printService;
    private final Errors errors;

    private final ObservableList<ItemInput> items = FXCollections.observableArrayList();
    private CashSale editing;

    public CashSaleController(CashSaleService cashSaleService, CustomerService customerService,
                              SessionContext session, DocumentPrintService printService, Errors errors) {
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.session = session;
        this.printService = printService;
        this.errors = errors;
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
                SalesDocumentStatus.CASH_SALES.name(),
                SalesDocumentStatus.PARTIALLY_PAID.name(),
                SalesDocumentStatus.PAID.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.setConverter(EnumLabels.forName(name -> SalesDocumentStatus.valueOf(name).label()));
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                load(selected);
            }
            updateActions();
        });

        newButton.setDisable(!session.canAdd(ModuleCode.CASH_SALES));
        onNew();
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        SalesDocumentStatus status = ALL_STATUSES.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null
                : SalesDocumentStatus.valueOf(statusFilter.getValue());

        List<CashSale> found = cashSaleService.search(searchField.getText(), status, false);
        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " cash sale" : " cash sales"));
        updateActions();
    }

    private void bindTable() {
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getDocumentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getCustomer().getCustomerName()));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().getTotalAmount())));
        colOutstanding.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().getOutstandingAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));
    }

    @FXML
    private void onNew() {
        table.getSelectionModel().clearSelection();
        editing = null;
        formTitle.setText("New cash sale");
        customerField.setValue(null);
        numberField.clear();
        numberField.setDisable(false);
        dateField.setValue(null);
        items.clear();
        updateTotal();
        hideAlert();
        updateActions();
    }

    private void load(CashSale sale) {
        editing = sale;
        formTitle.setText("Cash sale " + sale.getDocumentNumber());
        customerField.setValue(sale.getCustomer());
        numberField.setText(sale.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(sale.getDocumentDate());

        items.setAll(sale.getItems().stream()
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
            CashSaleService.Form form = new CashSaleService.Form(
                    customerField.getValue() == null ? null : customerField.getValue().getCustomerId(),
                    numberField.isDisabled() ? null : numberField.getText(),
                    dateField.getValue());

            if (editing == null) {
                cashSaleService.create(form, List.copyOf(items));
            } else {
                cashSaleService.update(editing.getDocumentId(), form, List.copyOf(items));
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
        CashSale selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Delete cash sale",
                "Delete " + selected.getDocumentNumber() + "?\n\n"
                        + "A cash sale that a payment has knocked off cannot be deleted; it can only "
                        + "be viewed.")) {
            return;
        }
        try {
            cashSaleService.delete(selected.getDocumentId());
            onNew();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Delete cash sale", errors.describe(failure));
        }
    }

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
        boolean mayEdit = session.canEdit(ModuleCode.CASH_SALES);

        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.CASH_SALES)
                : !mayEdit);
        deleteButton.setDisable(!hasSelection || !mayEdit);
    }


    /** Prints this document with the layout in force (CUBS_14) and opens the PDF. */
    @FXML
    private void onPrintPdf() {
        CashSale selected = table.getSelectionModel().getSelectedItem();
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
            printService.printCashSale(selected.getDocumentId(), target.toPath());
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
