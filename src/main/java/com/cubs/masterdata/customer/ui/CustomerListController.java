package com.cubs.masterdata.customer.ui;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_02 Manage Customer: master and detail on one screen. */
@Component
public class CustomerListController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Customer> table;
    @FXML private TableColumn<Customer, String> colName;
    @FXML private TableColumn<Customer, String> colPhone;
    @FXML private TableColumn<Customer, String> colAttention;
    @FXML private TableColumn<Customer, String> colEmail;
    @FXML private TableColumn<Customer, String> colStatus;

    @FXML private Button addButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private TextField nameField;
    @FXML private TextField phoneField;
    @FXML private TextField attentionField;
    @FXML private TextField emailField;
    @FXML private TextField registrationField;
    @FXML private TextArea addressField;
    @FXML private TextArea billingAddressField;
    @FXML private Button saveButton;

    private final CustomerService customerService;
    private final SessionContext session;
    private final Errors errors;

    private Customer editing;

    public CustomerListController(CustomerService customerService, SessionContext session, Errors errors) {
        this.customerService = customerService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colPhone.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getPhone()));
        colAttention.setCellValueFactory(cell -> new SimpleStringProperty(nullToEmpty(cell.getValue().getAttention())));
        colEmail.setCellValueFactory(cell -> new SimpleStringProperty(nullToEmpty(cell.getValue().getEmail())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES, RecordStatus.ACTIVE.name(), RecordStatus.INACTIVE.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                loadIntoForm(selected);
            }
            updateActionState();
        });

        addButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        clearForm();
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        RecordStatus status = ALL_STATUSES.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null
                : RecordStatus.valueOf(statusFilter.getValue());

        List<Customer> found = customerService.search(searchField.getText(), status);
        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " customer" : " customers"));
        updateActionState();
    }

    @FXML
    private void onAdd() {
        table.getSelectionModel().clearSelection();
        clearForm();
        nameField.requestFocus();
    }

    @FXML
    private void onCancel() {
        table.getSelectionModel().clearSelection();
        clearForm();
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            CustomerService.Form form = new CustomerService.Form(
                    nameField.getText(), registrationField.getText(), phoneField.getText(),
                    emailField.getText(), addressField.getText(), billingAddressField.getText(),
                    attentionField.getText());

            if (editing == null) {
                customerService.create(form);
            } else {
                customerService.update(editing.getCustomerId(), form);
            }
            clearForm();
            refresh();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onDeactivate() {
        Customer selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate customer",
                "Deactivate '" + selected.getCustomerName() + "'?\n\n"
                        + "The customer is removed from the active list but the record is kept for the "
                        + "documents and audit records that refer to it.")) {
            return;
        }
        try {
            customerService.deactivate(selected.getCustomerId());
            table.getSelectionModel().clearSelection();
            clearForm();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate customer", errors.describe(failure));
        }
    }

    private void loadIntoForm(Customer customer) {
        editing = customer;
        formTitle.setText("Customer: " + customer.getCustomerName());
        nameField.setText(customer.getCustomerName());
        phoneField.setText(customer.getPhone());
        attentionField.setText(customer.getAttention());
        emailField.setText(customer.getEmail());
        registrationField.setText(customer.getRegistrationNo());
        addressField.setText(customer.getAddress());
        billingAddressField.setText(customer.getBillingAddress());
        hideAlert();
        updateActionState();
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("New customer");
        nameField.clear();
        phoneField.clear();
        attentionField.clear();
        emailField.clear();
        registrationField.clear();
        addressField.clear();
        billingAddressField.clear();
        hideAlert();
        updateActionState();
    }

    private void updateActionState() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.CUSTOMER));
        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.CUSTOMER)
                : !session.canEdit(ModuleCode.CUSTOMER));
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

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
