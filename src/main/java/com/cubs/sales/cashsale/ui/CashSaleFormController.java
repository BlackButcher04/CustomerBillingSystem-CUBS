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
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
import com.cubs.sales.transfer.TransferService;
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
    @FXML private ComboBox<Customer> customerField;
    @FXML private Button addCustomerButton;
    @FXML private TextField customerNameField;
    @FXML private Label customerDetailsLabel;
    @FXML private Label customerHintLabel;
    @FXML private TextField itemDescriptionField;
    @FXML private TextField itemUomField;
    @FXML private TextField itemQuantityField;
    @FXML private TextField itemPriceField;
    @FXML private TableView<ItemInput> itemTable;
    @FXML private TableColumn<ItemInput, String> colLineNo;
    @FXML private TableColumn<ItemInput, String> colItemDescription;
    @FXML private TableColumn<ItemInput, String> colItemUom;
    @FXML private TableColumn<ItemInput, String> colItemQty;
    @FXML private TableColumn<ItemInput, String> colItemPrice;
    @FXML private TableColumn<ItemInput, String> colItemTotal;
    @FXML private Label totalLabel;
    @FXML private Label outstandingLabel;
    @FXML private Label statusLabel;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button deleteButton;

    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Modals modals;
    private final TransferService transferService;
    private final DocumentPrintService printService;
    private final Errors errors;

    private final ObservableList<ItemInput> items = FXCollections.observableArrayList();
    private CashSale editing;

    public CashSaleFormController(CashSaleService cashSaleService, CustomerService customerService,
                                  SessionContext session, SceneRouter router, Modals modals,
                                  TransferService transferService,
                                  DocumentPrintService printService, Errors errors) {
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.session = session;
        this.router = router;
        this.modals = modals;
        this.transferService = transferService;
        this.printService = printService;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        customerField.setConverter(customerConverter());
        colLineNo.setCellValueFactory(cell -> new SimpleStringProperty(
                String.valueOf(items.indexOf(cell.getValue()) + 1)));
        colItemDescription.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().description()));
        colItemUom.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().uom()));
        colItemQty.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.quantity(cell.getValue().quantity())));
        colItemPrice.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().unitPrice())));
        colItemTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(lineTotal(cell.getValue()))));
        itemTable.setItems(items);

        addCustomerButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        customerField.valueProperty().addListener((observable, previous, next) -> showCustomer(next));
    }

    public void startNew() {
        editing = null;
        titleLabel.setText("New cash sale");
        subtitleLabel.setText("A bill reduces the customer's outstanding balance only once payments are applied.");
        reloadCustomers();
        customerField.setValue(null);
        numberField.clear();
        numberField.setDisable(false);
        dateField.setValue(null);
        items.clear();
        if (transferLabel != null) {
            transferLabel.setText("");
        }
        customerNameField.clear();
        customerDetailsLabel.setText("");
        customerHintLabel.setText("");
        statusLabel.setText("");
        outstandingLabel.setText(Formats.money(BigDecimal.ZERO));
        updateTotal();
        hideAlert();
        updateActions();
    }

    public void startEdit(CashSale sale) {
        editing = sale;
        titleLabel.setText("Cash sale " + sale.getDocumentNumber());
        subtitleLabel.setText("A bill that a payment has knocked off cannot be deleted, only viewed.");
        reloadCustomers();
        selectCustomer(sale.getCustomer());
        numberField.setText(sale.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(sale.getDocumentDate());
        items.setAll(sale.getItems().stream()
                .map(line -> new ItemInput(line.getDescription(), line.getUom(),
                        line.getQuantity(), line.getUnitPrice()))
                .toList());
        customerHintLabel.setText("Issued under '" + sale.displayCustomerName() + "'.");
        statusLabel.setText("Status " + sale.getStatus().label());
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

    private void updateCustomerDetails(Customer customer) {
        if (customer == null) {
            customerDetailsLabel.setText("");
            return;
        }
        StringBuilder text = new StringBuilder();
        appendPart(text, customer.getAddress());
        appendPart(text, customer.getPhone());
        appendPart(text, customer.getAttention() == null ? null : "Attn " + customer.getAttention());
        customerDetailsLabel.setText(text.toString());
    }

    private void appendPart(StringBuilder text, String part) {
        if (part == null || part.isBlank()) {
            return;
        }
        if (text.length() > 0) {
            text.append("  \u00b7  ");
        }
        text.append(part);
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
                    dateField.getValue(),
                    customerNameField.getText());

            if (editing == null) {
                cashSaleService.create(form, List.copyOf(items));
            } else {
                cashSaleService.update(editing.getDocumentId(), form, List.copyOf(items));
            }
            onBack();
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

    private BigDecimal lineTotal(ItemInput item) {
        if (item.quantity() == null || item.unitPrice() == null) {
            return BigDecimal.ZERO;
        }
        return item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
    }

    private void updateTotal() {
        totalLabel.setText(Formats.money(items.stream()
                .map(this::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private void updateActions() {
        boolean mayAdd = session.canAdd(ModuleCode.CASH_SALES);
        boolean mayEdit = session.canEdit(ModuleCode.CASH_SALES);
        saveButton.setDisable(editing == null ? !mayAdd : !mayEdit);
        deleteButton.setDisable(editing == null || !mayEdit);
        printButton.setDisable(editing == null);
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
