package com.cubs.sales.payment.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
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
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.payment.Payment;
import com.cubs.sales.payment.PaymentService;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.springframework.stereotype.Component;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;

/**
 * CUBS_05 Knockoff Payment, as a dedicated page.
 *
 * <p>The knock-off grid is the reason for the extra room: bills that still owe money appear oldest
 * first, in the order the payment will be applied, and the ticked outstanding is shown beside the
 * amount so E-3 is visible before it is triggered.</p>
 */
@Component
public class PaymentFormController {

    /** A bill row with its own "selected" flag. */
    public static final class BillRow {
        private final CashSale bill;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        BillRow(CashSale bill) {
            this.bill = bill;
        }

        public CashSale bill() {
            return bill;
        }

        public BooleanProperty selectedProperty() {
            return selected;
        }
    }

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Customer> customerField;
    @FXML private Button addCustomerButton;
    @FXML private ComboBox<PaymentType> typeField;
    @FXML private DatePicker dateField;
    @FXML private TextField descriptionField;
    @FXML private TableView<BillRow> billTable;
    @FXML private TableColumn<BillRow, Boolean> colPick;
    @FXML private TableColumn<BillRow, String> colBillNumber;
    @FXML private TableColumn<BillRow, String> colBillDate;
    @FXML private TableColumn<BillRow, String> colBillTotal;
    @FXML private TableColumn<BillRow, String> colBillOutstanding;
    @FXML private Label selectedOutstandingLabel;
    @FXML private TextField amountField;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button deleteButton;

    private final PaymentService paymentService;
    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Modals modals;
    private final DocumentPrintService printService;
    private final Errors errors;

    private Payment editing;

    public PaymentFormController(PaymentService paymentService, CashSaleService cashSaleService,
                                 CustomerService customerService, PaymentTypeService paymentTypeService,
                                 SessionContext session, SceneRouter router, Modals modals,
                                 DocumentPrintService printService, Errors errors) {
        this.paymentService = paymentService;
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.router = router;
        this.modals = modals;
        this.printService = printService;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        bindBillTable();
        customerField.setConverter(customerConverter());
        customerField.valueProperty().addListener((observable, previous, next) -> loadBills());
        typeField.setConverter(typeConverter());
        typeField.setItems(FXCollections.observableArrayList(paymentTypeService.active()));
        addCustomerButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
    }

    // ------------------------------------------------------------------ loading

    public void startNew() {
        editing = null;
        titleLabel.setText("New payment");
        subtitleLabel.setText("Tick the bills this payment settles. Bills appear oldest first.");
        customerField.setValue(null);
        typeField.setValue(typeField.getItems().isEmpty() ? null : typeField.getItems().get(0));
        dateField.setValue(null);
        // CUBS_05 rule: the description is filled in automatically with "Payments".
        descriptionField.setText("Payments");
        amountField.clear();
        billTable.setItems(FXCollections.observableArrayList());
        updateSelectedOutstanding();
        hideAlert();
        updateActions();
    }

    public void startEdit(Payment payment) {
        editing = payment;
        titleLabel.setText("Payment " + payment.getDocumentNumber());
        subtitleLabel.setText("Deleting this payment reverses the amount from the bills it knocked off.");
        reloadCustomers();
        customerField.setValue(payment.getCustomer());
        typeField.setValue(payment.getPaymentType());
        dateField.setValue(payment.getPaymentDate());
        descriptionField.setText(payment.getDescription());
        amountField.setText(payment.getAmount().toPlainString());
        loadBills();
        hideAlert();
        updateActions();
    }

    private void reloadCustomers() {
        customerField.setItems(FXCollections.observableArrayList(customerService.active()));
    }

    private void loadBills() {
        Customer customer = customerField.getValue();
        if (customer == null) {
            billTable.setItems(FXCollections.observableArrayList());
            updateSelectedOutstanding();
            return;
        }
        List<BillRow> rows = cashSaleService.outstandingFor(customer.getCustomerId()).stream()
                .map(BillRow::new)
                .toList();
        rows.forEach(row -> row.selectedProperty()
                .addListener((observable, previous, next) -> updateSelectedOutstanding()));
        billTable.setItems(FXCollections.observableArrayList(rows));
        updateSelectedOutstanding();
    }

    private void bindBillTable() {
        colPick.setCellValueFactory(cell -> cell.getValue().selectedProperty());
        colPick.setCellFactory(CheckBoxTableCell.forTableColumn(colPick));
        colPick.setEditable(true);
        colBillNumber.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().bill().getDocumentNumber()));
        colBillDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().bill().getDocumentDate())));
        colBillTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().bill().getTotalAmount())));
        colBillOutstanding.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().bill().getOutstandingAmount())));
        billTable.setEditable(true);
    }

    private void updateSelectedOutstanding() {
        BigDecimal total = billTable.getItems().stream()
                .filter(row -> row.selectedProperty().get())
                .map(row -> row.bill().getOutstandingAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        selectedOutstandingLabel.setText(Formats.money(total));
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void onAddCustomer() {
        Customer[] created = new Customer[1];
        modals.open(owner(), "/fxml/customer-form.fxml", "New customer", (CustomerFormController form) -> {
            form.onSaved(saved -> created[0] = saved);
            form.startNew();
        });
        if (created[0] != null) {
            reloadCustomers();
            customerField.setValue(created[0]);
            hideAlert();
        }
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            PaymentService.Form form = new PaymentService.Form(
                    customerField.getValue() == null ? null : customerField.getValue().getCustomerId(),
                    typeField.getValue() == null ? null : typeField.getValue().getPaymentTypeId(),
                    dateField.getValue(),
                    parseAmount(),
                    descriptionField.getText(),
                    null);

            List<Integer> billIds = billTable.getItems().stream()
                    .filter(row -> row.selectedProperty().get())
                    .map(row -> row.bill().getDocumentId())
                    .toList();

            if (editing == null) {
                paymentService.create(form, billIds);
            } else {
                paymentService.update(editing.getPaymentId(), form, billIds);
            }
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (NumberFormatException notANumber) {
            showAlert("Enter the payment amount as a number such as 150.00.");
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDelete() {
        if (editing == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Delete payment",
                "Delete " + editing.getDocumentNumber() + "?\n\n"
                        + "The amount is reversed from the bills it knocked off, and their status "
                        + "returns to Cash sales or Partially paid.")) {
            return;
        }
        try {
            paymentService.delete(editing.getPaymentId());
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    @FXML
    private void onPrintPdf() {
        if (editing == null) {
            showAlert("Save the payment before printing the receipt.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the receipt as a PDF");
        chooser.setInitialFileName(editing.getDocumentNumber() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }
        try {
            printService.printReceipt(editing.getPaymentId(), target.toPath());
            Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
        }
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.PAYMENT);
    }

    private BigDecimal parseAmount() {
        String text = amountField.getText();
        if (text == null || text.isBlank()) {
            throw new CubsException(ErrorCode.PAYMENT_INCOMPLETE);
        }
        return new BigDecimal(text.trim().replace(",", ""));
    }

    private void updateActions() {
        saveButton.setDisable(!session.canAdd(ModuleCode.PAYMENT));
        deleteButton.setDisable(editing == null || !session.canEdit(ModuleCode.PAYMENT));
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

    private StringConverter<PaymentType> typeConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(PaymentType type) {
                return type == null ? "" : type.getTypeName();
            }

            @Override
            public PaymentType fromString(String text) {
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
