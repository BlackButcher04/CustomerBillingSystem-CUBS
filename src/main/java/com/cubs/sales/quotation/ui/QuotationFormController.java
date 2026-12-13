package com.cubs.sales.quotation.ui;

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
import com.cubs.sales.document.ItemInput;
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
    @FXML private Label modeLabel;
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

    @FXML private Label subtotalLabel;
    @FXML private Label totalLabel;
    /** The document's status, standing where the cash sale screen puts its own. */
    @FXML private Label statusLabel;
    /** Number, date, validity and references. Frozen while viewing, so nothing is typed in vain. */
    @FXML private javafx.scene.layout.VBox documentCard;
    @FXML private Button saveButton;
    @FXML private Button printButton;
    @FXML private Button transferButton;
    @FXML private Button deleteButton;
    @FXML private Button newButton;
    @FXML private Button editButton;
    @FXML private Button cancelButton;
    @FXML private VBox formBody;

    /** False until Edit is pressed: the form opens read-only. */
    private boolean editingMode;

    /** Form state as displayed, so an exit can tell whether work would be lost. */
    private String baseline;

    private final QuotationService quotationService;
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
    private Quotation editing;

    public QuotationFormController(QuotationService quotationService, CustomerService customerService,
                                   SessionContext session, SceneRouter router, Modals modals,
                                   TransferService transferService,
                                   DocumentPrintService printService, DocumentPrinter documentPrinter, Errors errors, NumberGenerator numberGenerator,
                              ReportTemplateService templateService) {
        this.quotationService = quotationService;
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
        Dates.apply(validUntilField);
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

    // ------------------------------------------------------------------ loading

    public void startNew() {
        editing = null;
        editingMode = true;
        heading("New quotation");
        headingDetail("A quotation may be edited or deleted until it is transferred to cash sales.");
        reloadCustomers();
        customerField.setValue(null);
        numberField.clear();
        showNextNumber(DocumentType.QUOTATION);
        numberField.setDisable(false);
        dateField.setValue(java.time.LocalDate.now());
        validUntilField.setValue(null);
        ref1Field.clear();
        ref2Field.clear();
        items.clear();
        customerNameField.clear();
        customerDetailsLabel.setText("");
        if (transferLabel != null) {
            transferLabel.setText("");
        }
        customerHintLabel.setText("");
        if (statusLabel != null) {
            statusLabel.setText("");
        }
        updateTotals();
        hideAlert();
        updateActions();
    }

    public void startEdit(Quotation quotation) {
        editing = quotation;
        editingMode = false;
        heading("Quotation " + quotation.getDocumentNumber());
        headingDetail("Transferring it creates a cash sale and reduces the remaining quantity.");
        reloadCustomers();
        selectCustomer(quotation.getCustomer());
        numberField.setText(quotation.getDocumentNumber());
        numberField.setDisable(true);
        dateField.setValue(quotation.getDocumentDate());
        validUntilField.setValue(quotation.getValidUntil());
        ref1Field.setText(quotation.getRef1());
        if (paymentTermsField != null) {
            paymentTermsField.setText(nullToEmptyOf(editing.getPaymentTerms()));
            deliveryTermsField.setText(nullToEmptyOf(editing.getDeliveryTerms()));
            validityTextField.setText(nullToEmptyOf(editing.getValidityText()));
            notesTextField.setText(nullToEmptyOf(editing.getNotesText()));
        }
        ref2Field.setText(quotation.getRef2());
        if (statusLabel != null) {
            statusLabel.setText("Status " + quotation.getStatus().label());
        }

        items.setAll(quotation.getItems().stream()
                .map(line -> new ItemInput(line.getDescription(), line.getUom(),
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
        try {
            Integer quantity = Integer.valueOf(itemQuantityField.getText().trim());
            BigDecimal price = new BigDecimal(itemPriceField.getText().trim());
            items.add(new ItemInput(itemDescriptionField.getText(), itemUomField.getText(), quantity, price));

            itemDescriptionField.clear();
            itemQuantityField.clear();
            itemPriceField.clear();
            itemDescriptionField.requestFocus();
            updateTotals();
        } catch (NumberFormatException notANumber) {
            showAlert("Enter a whole quantity and a price such as 12.50.");
        }
    }

    @FXML
    private void onRemoveItem() {
        ItemInput selected = itemTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            items.remove(selected);
            updateTotals();
        }
    }

    // ------------------------------------------------------------------ actions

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
                numberField.setPromptText(prompt);
    }
    private void applyMode() {
        refreshHeader();
        if (formBody != null) {
            formBody.setDisable(!editingMode);
        }
        // The Document card holds the date, the validity and the references. Disabling only the
        // body left them live in view mode, so an operator could pick a date that Save would
        // never keep. The totals beside it stay readable.
        if (documentCard != null) {
            documentCard.setDisable(!editingMode);
        }        if (modeLabel != null) {
            modeLabel.setText("View only - press Edit to change this document.");
            modeLabel.setVisible(!editingMode);
            modeLabel.setManaged(!editingMode);
        }
        baseline = snapshot();
        // the sidebar must not take the operator away from a half-written document
        router.setEditInProgress(editingMode ? () -> Boolean.TRUE : null);

        // New and Edit give way to Save and Cancel while the record is being changed
        // an empty note still claims a line, so it appears only when it has something to say
        if (transferLabel != null) {
            showIf(transferLabel, transferLabel.getText() != null && !transferLabel.getText().isBlank());
        }        showIf(newButton, !editingMode);
        showIf(editButton, !editingMode);
        showIf(deleteButton, !editingMode);
        showIf(saveButton, editingMode);
        showIf(cancelButton, editingMode);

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
        if (!confirmDiscard("Cancel")) {
            return;
        }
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
                    dateField.getValue(),
                      customerNameField.getText(),
                      paymentTermsField.getText(), deliveryTermsField.getText(),
                      validityTextField.getText(), notesTextField.getText());

            if (editing == null) {
                quotationService.create(form, List.copyOf(items));
            } else {
                quotationService.update(editing.getDocumentId(), form, List.copyOf(items));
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
            showAlert("Open a saved quotation before deleting it.");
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
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    /** Straight to the default printer, no file dialog. */
    @FXML
    private void onPrint() {
        if (editing == null) { showAlert("Save the quotation before printing it."); return; }
        Integer documentId = editing.getDocumentId();
        withChosenFormat(ReportTemplateKey.QUOTATION, editing.getDocumentNumber(), templateId -> {
            try {
                java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-print-", ".pdf");
                printService.printQuotation(documentId, pdf, templateId);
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
        if (editing == null) { showAlert("Save the quotation before printing it."); return; }
        Integer documentId = editing.getDocumentId();
        withChosenFormat(ReportTemplateKey.QUOTATION, editing.getDocumentNumber(), templateId -> {
            try {
                documentPrinter.preview(printService.previewQuotation(documentId, templateId));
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
            showAlert("Save the quotation before printing it.");
            return;
        }
        Integer targetId = editing.getDocumentId();
        String documentNumber = editing.getDocumentNumber();
        withChosenFormat(ReportTemplateKey.QUOTATION, documentNumber, templateId -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save the quotation as a PDF");
            chooser.setInitialFileName(documentNumber + ".pdf");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF document", "*.pdf"));
            File target = chooser.showSaveDialog(owner());
            if (target == null) {
                return;
            }
            try {
                printService.printQuotation(targetId, target.toPath(), templateId);
                Dialogs.info(owner(), "Print", "The PDF was saved to\n" + target.getAbsolutePath());
            } catch (java.io.IOException failure) {
                Dialogs.error(owner(), "Print", "The file could not be written: " + failure.getMessage());
            }
        });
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
        router.showModule(ModuleCode.QUOTATION);
    }

    // ------------------------------------------------------------------ state

    private BigDecimal lineTotal(ItemInput item) {
        if (item.quantity() == null || item.unitPrice() == null) {
            return BigDecimal.ZERO;
        }
        return item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
    }

    private void updateTotals() {
        BigDecimal subtotal = items.stream()
                .map(this::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        subtotalLabel.setText(Formats.money(subtotal));
        totalLabel.setText(Formats.money(subtotal));
    }

    private void updateActions() {
        // the sidebar must not take the operator away from a half-written document
        router.setEditInProgress(editingMode ? () -> Boolean.TRUE : null);

        // New and Edit give way to Save and Cancel while the record is being changed
        // an empty note still claims a line, so it appears only when it has something to say
        if (transferLabel != null) {
            showIf(transferLabel, transferLabel.getText() != null && !transferLabel.getText().isBlank());
        }        showIf(newButton, !editingMode);
        showIf(editButton, !editingMode);
        showIf(deleteButton, !editingMode);
        showIf(saveButton, editingMode);
        showIf(cancelButton, editingMode);

        boolean mayAdd = session.canAdd(ModuleCode.QUOTATION);
        boolean mayEdit = session.canEdit(ModuleCode.QUOTATION);

        saveButton.setDisable(editing == null ? !mayAdd : !mayEdit);
        deleteButton.setDisable(editing == null || !session.canDelete(ModuleCode.QUOTATION));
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
        return formBody == null || formBody.getScene() == null ? null : formBody.getScene().getWindow();
    }
}
