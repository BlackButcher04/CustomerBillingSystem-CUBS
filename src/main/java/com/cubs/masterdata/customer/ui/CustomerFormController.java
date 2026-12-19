package com.cubs.masterdata.customer.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.ModalController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.springframework.stereotype.Component;

import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;

import java.util.function.Consumer;

/**
 * CUBS_02 Manage Customer, as a dedicated page.
 *
 * <p>The same controller serves two callers: the Customers list, where Cancel returns to the
 * list, and the "add customer immediately" shortcut on a sales document, where it opens as a
 * modal and hands the new customer straight back to the picker.</p>
 */
@Component
public class CustomerFormController implements ModalController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private TextField codeField;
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

    private Stage stage;
    private Customer editing;
    private Consumer<Customer> onSaved = customer -> {
    };
    private Runnable onCancel = () -> {
    };

    public CustomerFormController(CustomerService customerService, SessionContext session, Errors errors) {
        this.customerService = customerService;
        this.session = session;
        this.errors = errors;
    }

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    /** What to do once a customer is saved: the list reloads, the document form selects it. */
    public void onSaved(Consumer<Customer> callback) {
        this.onSaved = callback;
    }

    public void onCancel(Runnable callback) {
        this.onCancel = callback;
    }

    // ------------------------------------------------------------------ loading

    public void startNew() {
        editing = null;
        titleLabel.setText("New customer");
        subtitleLabel.setText("Create a customer. They become available on quotations and cash sales immediately.");
        codeField.clear();
        codeField.setDisable(false);
        nameField.clear();
        phoneField.clear();
        attentionField.clear();
        emailField.clear();
        registrationField.clear();
        addressField.clear();
        billingAddressField.clear();
        metaLabel.setText("");
        hideAlert();
        saveButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        nameField.requestFocus();
    }

    public void startEdit(Customer customer) {
        editing = customer;
        titleLabel.setText("Customer: " + customer.getCustomerName());
        subtitleLabel.setText("Change the details. Documents already issued keep the details they were saved with.");
        codeField.setText(customer.getCustomerCode());
        codeField.setDisable(true);
        nameField.setText(customer.getCustomerName());
        phoneField.setText(customer.getPhone());
        attentionField.setText(customer.getAttention());
        emailField.setText(customer.getEmail());
        registrationField.setText(customer.getRegistrationNo());
        addressField.setText(customer.getAddress());
        billingAddressField.setText(customer.getBillingAddress());
        metaLabel.setText("Status " + customer.getStatus().label());
        hideAlert();
        saveButton.setDisable(!session.canEdit(ModuleCode.CUSTOMER));
        nameField.requestFocus();
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void onSave() {
        hideAlert();
        try {
            CustomerService.Form form = new CustomerService.Form(
                    codeField.getText(), nameField.getText(), registrationField.getText(), phoneField.getText(),
                    emailField.getText(), addressField.getText(), billingAddressField.getText(),
                    attentionField.getText());

            Customer saved = editing == null
                    ? customerService.create(form)
                    : customerService.update(editing.getCustomerId(), form);

            onSaved.accept(saved);
            close();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onCancel() {
        close();
        onCancel.run();
    }

    private void close() {
        if (stage != null) {
            stage.close();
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
}
