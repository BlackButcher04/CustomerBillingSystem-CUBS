package com.cubs.sales.payment.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.core.ui.Formats;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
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

import java.math.BigDecimal;
import java.io.File;
import java.util.List;

/**
 * CUBS_05 Knockoff Payment.
 *
 * <p>Choosing a customer loads the bills that still owe money, oldest first, exactly in the order
 * the payment will be applied. The selected total is shown next to the amount field so E-3 is
 * visible before it is triggered.</p>
 */
@Component
public class PaymentController {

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

    @FXML private TextField searchField;
    @FXML private TableView<Payment> table;
    @FXML private TableColumn<Payment, String> colNumber;
    @FXML private TableColumn<Payment, String> colDate;
    @FXML private TableColumn<Payment, String> colCustomer;
    @FXML private TableColumn<Payment, String> colType;
    @FXML private TableColumn<Payment, String> colAmount;
    @FXML private Button newButton;
    @FXML private Button deleteButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Customer> customerField;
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

    private final PaymentService paymentService;
    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final DocumentPrintService printService;
    private final Errors errors;

    private Payment editing;

    public PaymentController(PaymentService paymentService, CashSaleService cashSaleService,
                             CustomerService customerService, PaymentTypeService paymentTypeService,
                             SessionContext session, DocumentPrintService printService, Errors errors) {
        this.paymentService = paymentService;
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.printService = printService;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        bindTable();
        bindBillTable();

        customerField.setItems(FXCollections.observableArrayList(customerService.active()));
        customerField.setConverter(customerConverter());
        customerField.valueProperty().addListener((observable, previous, next) -> loadBills());

        typeField.setItems(FXCollections.observableArrayList(paymentTypeService.active()));
        typeField.setConverter(paymentTypeConverter());

        newButton.setDisable(!session.canAdd(ModuleCode.PAYMENT));
        onNew();
        refresh();
    }

    // ------------------------------------------------------------------ list

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        List<Payment> found = paymentService.search(searchField.getText(), null, null);
        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " payment" : " payments"));
        updateActions();
    }

    private void bindTable() {
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getPaymentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getCustomer().getCustomerName()));
        colType.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getPaymentType().getTypeName()));
        colAmount.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().getAmount())));
    }

    // ------------------------------------------------------------------ bills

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

    private void updateSelectedOutstanding() {
        BigDecimal total = billTable.getItems().stream()
                .filter(row -> row.selectedProperty().get())
                .map(row -> row.bill().getOutstandingAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        selectedOutstandingLabel.setText(Formats.money(total));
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

    // ------------------------------------------------------------------ actions

    @FXML
    private void onNew() {
        table.getSelectionModel().clearSelection();
        editing = null;
        formTitle.setText("New payment");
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
            onNew();
            refresh();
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
        Payment selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Delete payment",
                "Delete " + selected.getDocumentNumber() + "?\n\n"
                        + "The amount is reversed from the bills it knocked off, and their status "
                        + "returns to Cash sales or Partially paid.")) {
            return;
        }
        try {
            paymentService.delete(selected.getPaymentId());
            onNew();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Delete payment", errors.describe(failure));
        }
    }

    private BigDecimal parseAmount() {
        String text = amountField.getText();
        if (text == null || text.isBlank()) {
            throw new CubsException(com.cubs.core.error.ErrorCode.PAYMENT_INCOMPLETE);
        }
        return new BigDecimal(text.trim().replace(",", ""));
    }

    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        saveButton.setDisable(!session.canAdd(ModuleCode.PAYMENT));
        deleteButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.PAYMENT));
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

    private StringConverter<PaymentType> paymentTypeConverter() {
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


    /** Prints this document with the layout in force (CUBS_14) and opens the PDF. */
    @FXML
    private void onPrintPdf() {
        Payment selected = table.getSelectionModel().getSelectedItem();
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
            printService.printReceipt(selected.getPaymentId(), target.toPath());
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
