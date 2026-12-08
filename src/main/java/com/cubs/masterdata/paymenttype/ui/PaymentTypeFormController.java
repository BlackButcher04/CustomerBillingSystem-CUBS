package com.cubs.masterdata.paymenttype.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/** CUBS_08 Manage Payment Type, as a dedicated page. */
@Component
public class PaymentTypeFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private TextField codeField;
    @FXML private TextField nameField;
    @FXML private TextArea descriptionField;
    @FXML private Button saveButton;

    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    private PaymentType editing;

    public PaymentTypeFormController(PaymentTypeService paymentTypeService, SessionContext session,
                                     SceneRouter router, Errors errors) {
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    /** Keeps the shell header in step with the record on screen. */
    private void refreshHeader() {
        String title = titleLabel == null ? "" : titleLabel.getText();
        String detail = subtitleLabel == null ? "" : subtitleLabel.getText();
        router.updateHeader(title, detail);
    }
    public void startNew() {
        editing = null;
        titleLabel.setText("New payment type");
        subtitleLabel.setText("Payment methods offered when a bill is knocked off.");
        codeField.clear();
        codeField.setDisable(false);
        nameField.clear();
        descriptionField.clear();
        metaLabel.setText("");
        hideAlert();
        saveButton.setDisable(!session.canAdd(ModuleCode.PAYMENT_TYPE));
        refreshHeader();
        codeField.requestFocus();
    }

    public void startEdit(PaymentType type) {
        editing = type;
        titleLabel.setText("Payment type: " + type.getTypeName());
        subtitleLabel.setText("The code is stored in capitals and cannot be changed once saved.");
        codeField.setText(type.getCode());
        codeField.setDisable(true);
        nameField.setText(type.getTypeName());
        descriptionField.setText(type.getDescription());
        metaLabel.setText("Status " + type.getStatus().label());
        hideAlert();
        saveButton.setDisable(!session.canEdit(ModuleCode.PAYMENT_TYPE));
        refreshHeader();
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            PaymentTypeService.Form form = new PaymentTypeService.Form(
                    codeField.getText(), nameField.getText(), descriptionField.getText());

            if (editing == null) {
                paymentTypeService.create(form);
            } else {
                paymentTypeService.update(editing.getPaymentTypeId(), form);
            }
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.PAYMENT_TYPE);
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
