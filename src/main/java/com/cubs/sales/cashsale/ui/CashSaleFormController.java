package com.cubs.sales.cashsale.ui;

import com.cubs.core.error.CubsException;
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
import com.cubs.masterdata.customer.ui.CustomerFormController;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.NumberGenerator;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.ItemInput;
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
    @FXML private Label modeLabel;
    @FXML private Label transferLabel;
    @FXML private Label alertLabel;
    @FXML private TextField numberField;
    @FXML private TextField ref1Field;
    @FXML private TextField ref2Field;
    @FXML private DatePicker dateField;
    @FXML private CheckBox cancelledField;
    @FXML private ComboBox<Customer> customerField;
    @FXML private Button addCustomerButton;
    @FXML private TextField customerNameField;
    @FXML private TextField paymentTermsField;
    @FXML private TextField deliveryTermsField;
    @FXML private TextField validityTextField;
    @FXML private TextField notesTextField;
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
    /** The Document card: number, date and references. Frozen while viewing. */
    @FXML private javafx.scene.layout.VBox documentCard;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button deleteButton;
    @FXML private Button newButton;
    @FXML private Button editButton;
    @FXML private Button cancelButton;
    @FXML private VBox formBody;

    /** False until Edit is pressed: the form opens read-only. */
    private boolean editingMode;

    /** Form state as displayed, so an exit can tell whether work would be lost. */
    private String baseline;

    private final CashSaleService cashSaleService;
    private final CustomerService customerService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Modals modals;
    private final TransferService transferService;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final Errors errors;
    private final NumberGenerator numberGenerator;
    private final ReportTemplateService templateService;

    private final ObservableList<ItemInput> items = FXCollections.observableArrayList();
    private CashSale editing;

    public CashSaleFormController(CashSaleService cashSaleService, CustomerService customerService,
                                  SessionContext session, SceneRouter router, Modals modals,
                                  TransferService transferService,
                                  DocumentPrintService printService, DocumentPrinter documentPrinter, Errors errors, NumberGenerator numberGenerator,
                              ReportTemplateService templateService) {
        this.cashSaleService = cashSaleService;
        this.customerService = customerService;
        this.session = session;
        this.router = router;
        this.modals = modals;
        this.transferService = transferService;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.errors = errors;
        this.numberGenerator = numberGenerator;
        this.templateService = templateService;
    }

    @FXML
    private void initialize() {
        Dates.apply(dateField);
        customerField.setConverter(customerConverter());
        colLineNo.setCellValueFactory(cell -> new SimpleStringProperty(
                String.valueOf(items.indexOf(cell.getValue()) + 1)));
        colItemDescription.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().description()));
        colItemUom.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().uom()));
        colItemQty.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.quantity(cell.getValue().quantity())));
        colItemPrice.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().unitPrice())));
        colItemTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(lineTotal(cell.getValue()))));
        itemTable.setItems(items);

        addCustomerButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        customerField.valueProperty().addListener((observable, previous, next) -> showCustomer(next));
    }

    public void startNew() {
        editing = null;
        editingMode = true;
        heading("New cash sale");
        headingDetail("A bill reduces the customer's outstanding balance only once payments are applied.");
        reloadCustomers();
        customerField.setValue(null);
        numberField.clear();
        showNextNumber(DocumentType.CASH_SALE);
        numberField.setDisable(false);
        dateField.setValue(java.time.LocalDate.now());
        items.clear();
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
        heading("Cash sale " + sale.getDocumentNumber());
        headingDetail("A bill that a payment has knocked off cannot be deleted, only viewed.");
        reloadCustomers();
        selectCustomer(sale.getCustomer());
        numberField.setText(sale.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(sale.getDocumentDate());
        items.setAll(sale.getItems().stream()
                .map(line -> new ItemInput(line.getDescription(), line.getUom(),
                        line.getQuantity(), line.getUnitPrice()))
                .toList());
        if (cancelledField != null) {
            cancelledField.setDisable(!editingMode);
        }
        if (ref1Field != null) {
            ref1Field.setText(sale.getRef1() == null ? "" : sale.getRef1());
        if (paymentTermsField != null) {
            paymentTermsField.setText(nullToEmptyOf(editing.getPaymentTerms()));
            deliveryTermsField.setText(nullToEmptyOf(editing.getDeliveryTerms()));
            validityTextField.setText(nullToEmptyOf(editing.getValidityText()));
            notesTextField.setText(nullToEmptyOf(editing.getNotesText()));
        }
            ref2Field.setText(sale.getRef2() == null ? "" : sale.getRef2());
        }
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
    /** The page header labels are gone; the shell header carries the title now. */
    private static void setText(javafx.scene.control.Label label, String text) {
        if (label != null) {
            label.setText(text);
        }
    }
    private static String nullToEmptyOf(String value) {
        return value == null ? "" : value;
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
                owner(), "/fxml/print-format.fxml", "Choose a format",
                (com.cubs.reporting.print.ui.PrintFormatController form) ->
                        form.start(documentName, options, null));

        // Act only after the chooser has closed. Opening a file chooser, the print dialog or a
        // message box from inside that window's own event produced windows that painted blank or
        // ignored input, because its showAndWait loop was still unwinding underneath.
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
                numberField.setPromptText(prompt);
    }
    private void applyMode() {
        refreshHeader();
        if (formBody != null) {
            formBody.setDisable(!editingMode);
        }        if (modeLabel != null) {
            modeLabel.setText("View only - press Edit to change this document.");
            modeLabel.setVisible(!editingMode);
            modeLabel.setManaged(!editingMode);
        }
        // The date lives in the Document card, outside formBody, so it stayed choosable in view
        // mode and the change was silently dropped when Save was not on offer. The totals beside
        // it stay readable.
        if (documentCard != null) {
            documentCard.setDisable(!editingMode);
        }
        baseline = snapshot();
        // the sidebar must not take the operator away from a half-written document
        router.setEditInProgress(editingMode ? () -> Boolean.TRUE : null);

        // New and Edit give way to Save and Cancel while the record is being changed
        // an empty note still claims a line, so it appears only when it has something to say
        if (transferLabel != null) {
            showIf(transferLabel, transferLabel.getText() != null && !transferLabel.getText().isBlank());
        }        if (cancelledField != null) {
            cancelledField.setDisable(!editingMode);
        }
        if (ref1Field != null) {
            ref1Field.setDisable(!editingMode);
            ref2Field.setDisable(!editingMode);
        }
        showIf(newButton, !editingMode);
        showIf(editButton, !editingMode);
        showIf(deleteButton, !editingMode);
        showIf(saveButton, editingMode);
        showIf(cancelButton, editingMode);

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
        if (!confirmDiscard("Cancel")) {
            return;
        }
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
                    customerNameField.getText(),
            ref1Field == null ? null : ref1Field.getText(),
            ref2Field == null ? null : ref2Field.getText(),
            null, null, null, null);

            if (editing == null) {
                CashSale created = cashSaleService.create(form, List.copyOf(items));

                // POS flow: no "record a payment?" question. The payment form opens over this
                // one, already tendering for the bill just saved.
                com.cubs.sales.payment.ui.PaymentFormController tendering = modals.open(
                        owner(), "/fxml/payment-form.fxml", "Payment",
                        (com.cubs.sales.payment.ui.PaymentFormController payment) ->
                                payment.startForBill(created.getDocumentId()));

                if (tendering != null && !tendering.billKept()) {
                    // Cancel means no payment and no bill: the document is withdrawn again, and
                    // the form keeps everything typed so the operator can correct it and save.
                    cashSaleService.delete(created.getDocumentId());
                    numberField.clear();
                    showNextNumber(DocumentType.CASH_SALE);
                    return;
                }

                // Stay on the cash sale, refreshed, rather than dropping the operator on a list.
                startEdit(cashSaleService.load(created.getDocumentId()));
            } else {
                cashSaleService.update(editing.getDocumentId(), form, List.copyOf(items));
                onBack();
            }
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDelete() {
        if (editing == null) {
            showAlert("Open a saved cash sale before deleting it.");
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
        Integer documentId = editing.getDocumentId();
        withChosenFormat(ReportTemplateKey.CASH_SALE, editing.getDocumentNumber(), templateId -> {
            try {
                java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
                printService.printCashSale(documentId, pdf, templateId);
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
        if (editing == null) { showAlert("Save the cash sale before printing it."); return; }
        Integer documentId = editing.getDocumentId();
        withChosenFormat(ReportTemplateKey.CASH_SALE, editing.getDocumentNumber(), templateId -> {
            try {
                documentPrinter.preview(printService.previewCashSale(documentId, templateId));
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
            showAlert("Save the cash sale before printing it.");
            return;
        }
        Integer targetId = editing.getDocumentId();
        String documentNumber = editing.getDocumentNumber();
        withChosenFormat(ReportTemplateKey.CASH_SALE, documentNumber, templateId -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save the cash sale as a PDF");
            chooser.setInitialFileName(documentNumber + ".pdf");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
            File target = chooser.showSaveDialog(owner());
            if (target == null) {
                return;
            }
            try {
                printService.printCashSale(targetId, target.toPath(), templateId);
                Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
            } catch (java.io.IOException failure) {
                Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
            }
        });
    }

    /** Everything the operator could lose, in one comparable string. */
    private String snapshot() {
        StringBuilder text = new StringBuilder();
        text.append(numberField.getText()).append('|')
                .append(dateField.getValue()).append('|')
                .append(customerField.getValue()).append('|')
                .append(customerNameField.getText()).append('|')
                .append(items.size());
        for (ItemInput item : items) {
            text.append('|').append(item.description())
                    .append(',').append(item.quantity())
                    .append(',').append(item.unitPrice());
        }
        return text.toString();
    }

    /** Cancel and Back must not throw away typed work without asking. */
    private boolean confirmDiscard(String action) {
        if (baseline == null || baseline.equals(snapshot())) {
            return true;
        }
        return Dialogs.confirm(windowOf(), "Discard changes?",
                action + " will discard what you have changed on this form.");
    }

    private javafx.stage.Window windowOf() {
        return numberField == null || numberField.getScene() == null
                ? null
                : numberField.getScene().getWindow();
    }
    @FXML
    private void onBack() {
        if (!confirmDiscard("Leaving this page")) {
            return;
        }
        // leaving deliberately releases the guard, or the way out is blocked by it
        router.setEditInProgress(null);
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
        // the sidebar must not take the operator away from a half-written document
        router.setEditInProgress(editingMode ? () -> Boolean.TRUE : null);

        // New and Edit give way to Save and Cancel while the record is being changed
        // an empty note still claims a line, so it appears only when it has something to say
        if (transferLabel != null) {
            showIf(transferLabel, transferLabel.getText() != null && !transferLabel.getText().isBlank());
        }        if (cancelledField != null) {
            cancelledField.setDisable(!editingMode);
        }
        if (ref1Field != null) {
            ref1Field.setDisable(!editingMode);
            ref2Field.setDisable(!editingMode);
        }
        showIf(newButton, !editingMode);
        showIf(editButton, !editingMode);
        showIf(deleteButton, !editingMode);
        showIf(saveButton, editingMode);
        showIf(cancelButton, editingMode);

        boolean mayAdd = session.canAdd(ModuleCode.CASH_SALES);
        boolean mayEdit = session.canEdit(ModuleCode.CASH_SALES);
        boolean cancelled = editing != null && editing.getStatus() == SalesDocumentStatus.CANCELLED;
        saveButton.setDisable(editing == null ? !mayAdd : (!mayEdit || cancelled));
        deleteButton.setDisable(editing == null || !session.canDelete(ModuleCode.CASH_SALES));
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
        return formBody == null || formBody.getScene() == null ? null : formBody.getScene().getWindow();
    }
}
