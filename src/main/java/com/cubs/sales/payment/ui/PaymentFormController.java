package com.cubs.sales.payment.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.Dates;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.Modals;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.NumberGenerator;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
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
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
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
public class PaymentFormController implements com.cubs.core.ui.ModalController {

    /** A bill row with its own "selected" flag. */
    public static final class BillRow {
        private final CashSale bill;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        /** In edit mode, the amount this payment knocked off; null while creating one. */
        private final BigDecimal knockedOff;

        BillRow(CashSale bill) {
            this(bill, false, null);
        }

        BillRow(CashSale bill, boolean selected, BigDecimal knockedOff) {
            this.bill = bill;
            this.selected.set(selected);
            this.knockedOff = knockedOff;
        }

        public CashSale bill() {
            return bill;
        }

        public BooleanProperty selectedProperty() {
            return selected;
        }

        /** What the row means in this context: the allocation, or what is still owed. */
        public BigDecimal amountShown() {
            return knockedOff != null ? knockedOff : bill.getOutstandingAmount();
        }
    }

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private ComboBox<Customer> customerField;
    @FXML private ComboBox<PaymentType> typeField;
    @FXML private DatePicker dateField;

    /** The Document card: number, date and the bounced cheque tick. Frozen while viewing. */
    @FXML private javafx.scene.layout.VBox documentCard;
    /** Records a bounced cheque. One-way: the remedy is a new payment, not an undo. */
    @FXML private javafx.scene.control.CheckBox bouncedField;
    @FXML private DatePicker bouncedOnField;
    @FXML private Label nextNumberLabel;
    @FXML private TextField numberField;
    @FXML private TextField descriptionField;
    @FXML private TextField chequeField;
    @FXML private VBox billCard;
    @FXML private TableView<BillRow> billTable;
    @FXML private TableColumn<BillRow, Boolean> colPick;
    @FXML private TableColumn<BillRow, String> colBillNumber;
    @FXML private TableColumn<BillRow, String> colBillDate;
    @FXML private TableColumn<BillRow, String> colBillRef1;
    @FXML private TableColumn<BillRow, String> colBillRef2;
    @FXML private TableColumn<BillRow, String> colBillIssuedTo;
    @FXML private TableColumn<BillRow, String> colBillTotal;
    @FXML private TableColumn<BillRow, String> colBillOutstanding;
    @FXML private Label selectedOutstandingLabel;
    @FXML private TextField amountField;
    @FXML private Label changeLabel;
    @FXML private HBox pagePane;
    @FXML private VBox tenderPane;
    @FXML private Label depositValue;
    @FXML private TextField paidField;
    @FXML private Label tenderChangeLabel;
    @FXML private Label tenderHint;
    @FXML private ComboBox<PaymentType> tenderTypeField;
    @FXML private TextField tenderChequeField;
    @FXML private Button backButton;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button previewButton;
    @FXML private Button savePdfButton;
    @FXML private Button deleteButton;
    @FXML private Button newButton;
    @FXML private Button editButton;
    @FXML private Button cancelButton;
    @FXML private javafx.scene.layout.VBox formBody;

    /** False until Edit is pressed, so a saved payment opens read-only. */
    private boolean editingMode;

    /**
     * True while the dialog is tendering for the one bill a cash sale has just created.
     *
     * <p>There is no bill to choose in that mode, so the knock-off grid is not shown and the
     * payment can only be applied to that bill.</p>
     */
    private boolean tenderMode;

    /** The bill being tendered for; null in every other mode. */
    private CashSale tenderedBill;

    /**
     * Set when OK is pressed: the caller keeps the bill it just saved.
     *
     * <p>Cancel and the window's close button leave it false, which is how the cash sale form
     * knows to withdraw the bill again.</p>
     */
    private boolean billKept;

    private final PaymentService paymentService;
    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final SceneRouter router;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final Errors errors;
    private final NumberGenerator numberGenerator;
    private final ReportTemplateService templateService;
    private final Modals modals;

    private Payment editing;
    private Stage stage;

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    public PaymentFormController(PaymentService paymentService, CashSaleService cashSaleService,
                                 CustomerService customerService, PaymentTypeService paymentTypeService,
                                 SessionContext session, SceneRouter router,
                                 DocumentPrintService printService, DocumentPrinter documentPrinter, Errors errors, NumberGenerator numberGenerator,
                                   ReportTemplateService templateService, Modals modals) {
        this.paymentService = paymentService;
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.router = router;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.errors = errors;
        this.numberGenerator = numberGenerator;
        this.templateService = templateService;
        this.modals = modals;
    }

    @FXML
    private void initialize() {
        Dates.apply(dateField);
        bindBillTable();
        customerField.setConverter(customerConverter());
        customerField.valueProperty().addListener((observable, previous, next) -> loadBills());
        typeField.setConverter(typeConverter());
        typeField.setItems(FXCollections.observableArrayList(paymentTypeService.active()));
        typeField.valueProperty().addListener((observable, previous, next) -> updateSaveState());
        amountField.textProperty().addListener((observable, previous, next) -> updateChange());
        // The tender dialog has its own controls: it is the only thing on screen there, and the
        // page form's customer, description, number and date have no meaning in it.
        tenderTypeField.setConverter(typeConverter());
        tenderTypeField.setItems(FXCollections.observableArrayList(paymentTypeService.active()));
        tenderTypeField.valueProperty().addListener((observable, previous, next) -> updateSaveState());
        paidField.textProperty().addListener((observable, previous, next) -> updateTenderAmounts());
        // The picker must be filled when the form opens, not only when an existing payment is edited.
        reloadCustomers();
    }

    // ------------------------------------------------------------------ loading

    public void startNew() {
        editing = null;
        editingMode = true;
        // A fresh form is never tendering: the grid comes back, and nothing is kept yet.
        tenderMode = false;
        tenderedBill = null;
        billKept = false;
        heading("New payment");
        headingDetail("Tick the bills this payment settles. Bills appear oldest first.");
        // Without this the picker is empty on a new payment and no customer can be chosen.
        reloadCustomers();
        customerField.setValue(null);
        typeField.setValue(typeField.getItems().isEmpty() ? null : typeField.getItems().get(0));
        dateField.setValue(java.time.LocalDate.now());
        showNextNumber(DocumentType.PAYMENT);
        // CUBS_05 rule: the description is filled in automatically with "Payments".
        descriptionField.setText("Payments");
        if (chequeField != null) {
            chequeField.clear();
        }
        amountField.clear();
        paidField.clear();
        tenderChequeField.clear();
        tenderTypeField.setValue(tenderTypeField.getItems().isEmpty()
                ? null : tenderTypeField.getItems().get(0));
        showIf(tenderHint, false);
        tenderChangeLabel.setText("-");
        depositValue.setText("-");
        billTable.setDisable(false);
        billTable.setItems(FXCollections.observableArrayList());
        showBounceState(null);
        updateSelectedOutstanding();
        hideAlert();
        updateActions();
        applyMode();
    }

    /**
     * POS flow: opened over a freshly saved cash sale, tendering for that one bill.
     *
     * <p>The customer, the description, the number and the date are not asked for: the bill
     * already carries them, and the payment takes the bill's own number so the two can be matched.
     * What is left is the money — deposit, paid, change — and how it was paid.</p>
     */
    public void startForBill(Integer cashSaleId) {
        startNew();
        editingMode = true;
        tenderMode = true;
        billKept = false;
        tenderedBill = cashSaleService.load(cashSaleId);

        heading("Payment for " + tenderedBill.getDocumentNumber());
        headingDetail("Cash received, change given. Only this bill's outstanding is recorded.");

        // The bill fixes the customer: the service refuses a payment against another customer's
        // bill, so the picker must not offer the choice.
        customerField.setValue(tenderedBill.getCustomer());
        customerField.setDisable(true);

        billTable.setItems(FXCollections.observableArrayList());
        depositValue.setText(Formats.money(selectedOutstanding()));
        updateTenderAmounts();
        paidField.requestFocus();
        updateSelectedOutstanding();
        applyMode();
    }

    public void startEdit(Payment payment) {
        editing = payment;
        tenderMode = false;
        tenderedBill = null;
        if (numberField != null) {
            numberField.setText(payment.getDocumentNumber());
        }
        editingMode = false;
        heading("Payment " + payment.getDocumentNumber());
        headingDetail("Deleting this payment reverses the amount from the bills it knocked off.");
        reloadCustomers();
        customerField.setValue(payment.getCustomer());
        typeField.setValue(payment.getPaymentType());
        dateField.setValue(payment.getPaymentDate());
        showBounceState(payment);
        descriptionField.setText(payment.getDescription());
        if (chequeField != null) {
            chequeField.setText(payment.getChequeNumber() == null ? "" : payment.getChequeNumber());
        }
        amountField.setText(payment.getAmount().toPlainString());

        // An existing payment must show its own allocation. The outstanding list is the wrong
        // question here: a bill it settled is already paid, so it would not even appear.
        List<BillRow> allocated = paymentService.knockoffsOf(payment.getPaymentId()).stream()
                .map(knockoff -> new BillRow(cashSaleService.load(knockoff.getCashSaleId()), true,
                        knockoff.getKnockedOffAmount()))
                .toList();
        billTable.setItems(FXCollections.observableArrayList(allocated));
        billTable.setDisable(true);
        updateSelectedOutstanding();
        hideAlert();
        updateActions();
        applyMode();
    }

    /**
     * Reflects the payment's bounce state on the form.
     *
     * <p>A bounced cheque is final: the checkbox is shown ticked and disabled, because re-applying
     * the payment after the bills have been re-paid would count the same money twice. The remedy
     * is to record a new payment when the cheque clears.</p>
     */
    private void showBounceState(Payment payment) {
        if (bouncedField == null || bouncedOnField == null) {
            return;
        }
        boolean bounced = payment != null && payment.isBounced();
        bouncedField.setSelected(bounced);
        bouncedField.setDisable(payment == null || bounced || payment.getPaymentId() == null);
        bouncedOnField.setValue(bounced ? payment.getBouncedOn() : null);
        bouncedOnField.setDisable(bounced);
    }

    @FXML
    private void onToggleBounced() {
        if (bouncedField == null) {
            return;
        }
        if (editing == null || editing.getPaymentId() == null) {
            bouncedField.setSelected(false);
            return;
        }
        if (!bouncedField.isSelected()) {
            // One-way on purpose: see showBounceState.
            bouncedField.setSelected(true);
            showAlert("A bounced cheque cannot be un-bounced. Record a new payment when it clears.");
            return;
        }

        java.time.LocalDate on = bouncedOnField.getValue() == null
                ? java.time.LocalDate.now()
                : bouncedOnField.getValue();

        if (!com.cubs.core.ui.Dialogs.confirm(owner(), "Bounced cheque",
                "Mark payment " + editing.getDocumentNumber() + " as a bounced cheque?\n\n"
                        + "The bills it paid return to the outstanding list and need a new payment.")) {
            bouncedField.setSelected(false);
            return;
        }

        try {
            paymentService.bounce(editing.getPaymentId(), on);
            startEdit(paymentService.load(editing.getPaymentId()));
            showAlert("Marked as bounced. The bills it paid are outstanding again.");
        } catch (com.cubs.core.error.CubsException refusal) {
            bouncedField.setSelected(false);
            showAlert(errors.describe(refusal));
        } catch (RuntimeException unexpected) {
            bouncedField.setSelected(false);
            showAlert(errors.text("error.unexpected"));
        }
    }

    private void reloadCustomers() {        customerField.setItems(FXCollections.observableArrayList(customerService.active()));
    }

    private void loadBills() {
        if (tenderMode) {
            // One bill, already known: the grid is neither shown nor used.
            billTable.setItems(FXCollections.observableArrayList());
            updateSelectedOutstanding();
            return;
        }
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
        colBillRef1.setCellValueFactory(cell -> new SimpleStringProperty(
                text(cell.getValue().bill().getRef1())));
        colBillRef2.setCellValueFactory(cell -> new SimpleStringProperty(
                text(cell.getValue().bill().getRef2())));
        colBillIssuedTo.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().bill().displayCustomerName()));
        colBillTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().bill().getTotalAmount())));
        colBillOutstanding.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().amountShown())));
        billTable.setEditable(true);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private void updateSelectedOutstanding() {
        BigDecimal outstanding = selectedOutstanding();
        selectedOutstandingLabel.setText(outstanding.signum() > 0 ? Formats.money(outstanding) : "-");
        updateChange();
        updateSaveState();
    }

    /** What the ticked bills still owe — or, when tendering, what this one bill owes. */
    private BigDecimal selectedOutstanding() {
        if (tenderMode) {
            BigDecimal outstanding = tenderedBill == null ? null : tenderedBill.getOutstandingAmount();
            return outstanding == null ? BigDecimal.ZERO : outstanding;
        }
        return billTable.getItems().stream()
                .filter(row -> row.selectedProperty().get())
                .map(row -> row.amountShown())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** What the customer handed over; zero when the field is empty or not a number yet. */
    private BigDecimal received() {
        try {
            String text = amountField.getText();
            return text == null || text.isBlank()
                    ? BigDecimal.ZERO
                    : new BigDecimal(text.trim().replace(",", ""));
        } catch (NumberFormatException notANumber) {
            return BigDecimal.ZERO;
        }
    }

    /** The amount that will be recorded: never more than the bills owe. */
    private BigDecimal appliedAmount() {
        return received().min(selectedOutstanding());
    }

    private void updateChange() {
        if (changeLabel == null) {
            return;
        }
        if (editing != null) {
            // Change belongs to taking money now, not to looking at a payment already taken.
            changeLabel.setText("");
            return;
        }
        BigDecimal cash = received();
        BigDecimal outstanding = selectedOutstanding();

        if (cash.signum() <= 0) {
            changeLabel.setText("");
        } else if (cash.compareTo(outstanding) > 0) {
            changeLabel.setText("Change: " + Formats.money(cash.subtract(outstanding)));
        } else if (cash.compareTo(outstanding) < 0) {
            changeLabel.setText("Short by: " + Formats.money(outstanding.subtract(cash)));
        } else {
            changeLabel.setText("Exact amount.");
        }
    }

    /**
     * Deposit, change and the short-by note on the tender dialog.
     *
     * <p>The sample the owners work from shows the change only, so a part-paid bill is called out
     * underneath: the operator should not have to subtract in their head to notice it.</p>
     */
    private void updateTenderAmounts() {
        if (tenderChangeLabel == null) {
            return;
        }
        BigDecimal paid = tenderedOrNull();
        if (paid == null) {
            tenderChangeLabel.setText("-");
            showIf(tenderHint, false);
            return;
        }

        BigDecimal change = paid.subtract(selectedOutstanding());
        tenderChangeLabel.setText(Formats.money(change.signum() > 0 ? change : BigDecimal.ZERO));

        if (change.signum() < 0 && paid.signum() > 0) {
            tenderHint.setText("Short by " + Formats.money(change.negate())
                    + ": the bill will be partly paid and "
                    + Formats.money(change.negate()) + " stays outstanding.");
            showIf(tenderHint, true);
        } else {
            showIf(tenderHint, false);
        }
    }

    /** A payment needs a type, an amount and at least one ticked bill. */
    private void updateSaveState() {
        boolean permitted = editing == null
                ? session.canAdd(ModuleCode.PAYMENT)
                : session.canEdit(ModuleCode.PAYMENT);
        // Tendering accepts any cash received, including nothing at all: zero means "no payment
        // now", which is a legitimate answer rather than an incomplete form.
        boolean ready = tenderMode
                || (typeField.getValue() != null
                        && received().signum() > 0
                        && selectedOutstanding().signum() > 0);
        saveButton.setDisable(!editingMode || !permitted || !ready);
    }

    /** What the operator handed over into "Paid", or null when that field is not a number. */
    private BigDecimal tenderedOrNull() {
        String text = paidField.getText();
        if (text == null || text.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(text.trim().replace(",", ""));
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** Read-only until Edit is pressed, the same as every other transactional form. */
    /** The page header labels are gone; the shell header carries the title now. */
    private static void setText(javafx.scene.control.Label label, String text) {
        if (label != null) {
            label.setText(text);
        }
    }
    /** Shows or hides without leaving a gap, for the buttons that swap with the mode. */
    private static void showIf(javafx.scene.Node node, boolean visible) {
        if (node != null) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }
    /** What the page is called, held here because the shell header is the only title left. */
    private String headerTitle = "";
    private String headerDetail = "";

    private void heading(String title) {
        headerTitle = title == null ? "" : title;
        refreshHeader();
    }

    private void headingDetail(String detail) {
        headerDetail = detail == null ? "" : detail;
        refreshHeader();
    }

    /** Keeps the shell header in step with the record on screen. */
    private void refreshHeader() {
        if (router != null) {
            router.updateHeader(headerTitle, headerDetail);
        }
    }
    /** Shows the number that saving will issue, without consuming it. */
    /** Asks which format to use, then runs the action with it. */
    private void withChosenFormat(ReportTemplateKey key, String documentName,
                                  java.util.function.Consumer<Integer> action) {
        java.util.List<ReportTemplate> options = templateService.forType(key, session.require().userId());
        if (options.isEmpty()) {
            action.accept(null);
            return;
        }
        com.cubs.reporting.print.ui.PrintFormatController dialog = modals.open(
                stage, "/fxml/print-format.fxml", "Choose a format",
                (com.cubs.reporting.print.ui.PrintFormatController form) ->
                        form.start(documentName, options, null));

        // Act only after the chooser has closed; see the note in CashSaleFormController.
        if (dialog != null && dialog.chosen() != null) {
            action.accept(dialog.chosen().getTemplateId());
        }
    }
    private void showNextNumber(DocumentType type) {
        String prompt = "Generated if left empty";
        try {
            prompt = "Next: " + numberGenerator.previewNext(type);
        } catch (RuntimeException unavailable) {
            // no format defined yet: fall back to the neutral prompt rather than an error
        }
                if (numberField != null) { numberField.setText(prompt); }
    }
    private void applyMode() {
        refreshHeader();
        if (formBody != null) {
            formBody.setDisable(!editingMode);
        }
        // The Document card holds the date and the bounced-cheque tick. Only the body was frozen,
        // so the date stayed choosable in view mode and the change was silently dropped. The tick
        // is therefore available only while the record is being edited.
        if (documentCard != null) {
            documentCard.setDisable(!editingMode);
        }
        // the sidebar must not take the operator away from a half-written document
        router.setEditInProgress(editingMode ? () -> Boolean.TRUE : null);

        // New and Edit give way to Save and Cancel while the record is being changed
        showIf(newButton, !editingMode);
        showIf(editButton, !editingMode);
        showIf(deleteButton, !editingMode);
        if (deleteButton != null) {
            deleteButton.setDisable(editing == null || !session.canDelete(ModuleCode.PAYMENT));
        }
        if (printButton != null) {
            printButton.setDisable(editing == null);
        }
        showIf(saveButton, editingMode);
        showIf(cancelButton, editingMode);

        // Tendering for one bill: the page's customer, description, number, date and bill grid have
        // nothing to say there, so only the tender card is on screen, with OK and Cancel.
        showIf(pagePane, !tenderMode);
        showIf(tenderPane, tenderMode);
        showIf(backButton, !tenderMode);
        showIf(printButton, !tenderMode);
        showIf(previewButton, !tenderMode);
        showIf(savePdfButton, !tenderMode);
        showIf(billCard, !tenderMode);
        if (saveButton != null) {
            saveButton.setText(tenderMode ? "OK" : "Save payment");
        }
        if (customerField != null) {
            customerField.setDisable(tenderMode);
        }

        boolean mayAdd = session.canAdd(ModuleCode.PAYMENT);
        boolean mayEdit = session.canEdit(ModuleCode.PAYMENT);

        if (newButton != null) {
            newButton.setDisable(!mayAdd);
        }
        if (editButton != null) {
            editButton.setDisable(editingMode || editing == null || !mayEdit);
        }
        if (cancelButton != null) {
            cancelButton.setDisable(!editingMode);
        }
        updateSaveState();
    }

    @FXML
    private void onNewDocument() {
        startNew();
        applyMode();
    }

    @FXML
    private void onEditDocument() {
        editingMode = true;
        applyMode();
    }

    /**
     * Discards the changes and goes back to reading what is stored.
     *
     * <p>While tendering, Cancel is the operator saying no payment is being taken now: the dialog
     * closes, nothing is recorded, and the caller withdraws the bill it had just saved.</p>
     */
    @FXML
    private void onCancelEdit() {
        if (tenderMode) {
            billKept = false;
            onBack();
            return;
        }
        if (editing == null) {
            onBack();
            return;
        }
        startEdit(paymentService.load(editing.getPaymentId()));
    }

    /** True when OK was pressed: the caller keeps the cash sale it just saved. */
    public boolean billKept() {
        return billKept;
    }
    // ------------------------------------------------------------------ actions

    @FXML
    private void onSave() {
        hideAlert();
        if (tenderMode) {
            acceptTender();
            return;
        }
        if (typeField.getValue() == null) {
            showAlert("Choose a payment type before saving.");
            return;
        }
        if (received().signum() <= 0) {
            showAlert("Enter the cash received before saving.");
            return;
        }
        if (selectedOutstanding().signum() <= 0) {
            showAlert("Tick the bill this payment settles.");
            return;
        }
        try {
            PaymentService.Form form = new PaymentService.Form(
                    customerField.getValue() == null ? null : customerField.getValue().getCustomerId(),
                    typeField.getValue() == null ? null : typeField.getValue().getPaymentTypeId(),
                    dateField.getValue(),
                    appliedAmount(),
                    descriptionField.getText(),
                    null,
                    chequeField == null ? null : chequeField.getText());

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

    /**
     * OK on the tender dialog: record what was handed over against this one bill, or nothing.
     *
     * <p>A paid amount of zero is the operator saying the customer is not paying for this bill now.
     * No payment is recorded, the bill is kept exactly as it was saved, and the dialog closes.
     * Anything above the deposit is change, so only the deposit is recorded.</p>
     *
     * <p>The payment takes the bill's own document number. That is what lets the bill, the
     * payment and the printed receipt be matched by one number later.</p>
     */
    private void acceptTender() {
        BigDecimal tendered = tenderedOrNull();
        if (tendered == null) {
            showAlert("Enter the amount paid as a number such as 25.00.");
            return;
        }
        if (tendered.signum() < 0) {
            showAlert("The amount paid cannot be less than zero.");
            return;
        }

        BigDecimal outstanding = selectedOutstanding();
        if (tendered.signum() == 0 || outstanding.signum() <= 0) {
            billKept = true;
            onBack();
            return;
        }
        if (tenderTypeField.getValue() == null) {
            showAlert("Choose a payment method before saving.");
            return;
        }
        try {
            PaymentService.Form form = new PaymentService.Form(
                    tenderedBill.getCustomer().getCustomerId(),
                    tenderTypeField.getValue().getPaymentTypeId(),
                    tenderedBill.getDocumentDate(),
                    tendered.min(outstanding),
                    null,
                    null,
                    tenderChequeField == null ? null : tenderChequeField.getText());

            paymentService.create(form, List.of(tenderedBill.getDocumentId()),
                    tenderedBill.getDocumentNumber());
            billKept = true;
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (NumberFormatException notANumber) {
            showAlert("Enter the amount paid as a number such as 25.00.");
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDelete() {
        if (editing == null) {
            showAlert("Open a saved payment before deleting it.");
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

    /** Straight to the default printer, no file dialog. */
    @FXML
    private void onPrint() {
        if (editing == null) { showAlert("Save the payment before printing the receipt."); return; }
        Integer paymentId = editing.getPaymentId();
        withChosenFormat(ReportTemplateKey.PAYMENT_RECEIPT, "Payment receipt", templateId -> {
            try {
                java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
                printService.printReceipt(paymentId, pdf, templateId);
                documentPrinter.print(pdf, owner());
            } catch (java.io.IOException failure) {
                showAlert("The document could not be printed: " + failure.getMessage());
            } catch (RuntimeException failure) {
                showAlert(errors.text("error.unexpected"));
            }
        });
    }

    /** Opens the document so it can be read, and printed from the viewer if wanted. */
    @FXML
    private void onPreview() {
        if (editing == null) { showAlert("Save the payment before printing the receipt."); return; }
        Integer paymentId = editing.getPaymentId();
        withChosenFormat(ReportTemplateKey.PAYMENT_RECEIPT, "Payment receipt", templateId -> {
            try {
                documentPrinter.preview(printService.previewReceipt(paymentId, templateId));
            } catch (java.io.IOException failure) {
                showAlert("The preview could not be shown: " + failure.getMessage());
            } catch (RuntimeException failure) {
                showAlert(errors.text("error.unexpected"));
            }
        });
    }

    @FXML
    private void onPrintPdf() {
        if (editing == null) {
            showAlert("Save the payment before printing it.");
            return;
        }
        Integer targetId = editing.getPaymentId();
        String documentNumber = editing.getDocumentNumber();
        withChosenFormat(ReportTemplateKey.PAYMENT_RECEIPT, documentNumber, templateId -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save the payment as a PDF");
            chooser.setInitialFileName(documentNumber + ".pdf");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
            File target = chooser.showSaveDialog(owner());
            if (target == null) {
                return;
            }
            try {
                printService.printReceipt(targetId, target.toPath(), templateId);
                Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
            } catch (java.io.IOException failure) {
                Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
            }
        });
    }

    @FXML
    private void onBack() {
        // In a modal, closing is the exit; the cash sale underneath stays where it was.
        // isShowing matters: this controller is a singleton, so a stage from an earlier modal
        // is still referenced when the form is opened as a page, and closing it did nothing.
        if (stage != null && stage.isShowing()) {
            stage.close();
            stage = null;
            return;
        }
        stage = null;
        // leaving deliberately releases the guard, or the way out is blocked by it
        router.setEditInProgress(null);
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
        deleteButton.setDisable(editing == null || !session.canDelete(ModuleCode.PAYMENT));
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
        return formBody == null || formBody.getScene() == null ? null : formBody.getScene().getWindow();
    }
}
