package com.cubs.masterdata.customer.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.customer.CustomerCodeService;
import com.cubs.masterdata.customer.CustomerCodeSetting;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/**
 * CUBS_02: the customer code format settings, opened from Tools → Customer Code.
 *
 * <p>Gated by the existing CUSTOMER edit right; there is no separate access-control module for
 * this single row of settings. Saving is audit-logged against the CUSTOMER module.</p>
 */
@Component
public class CustomerCodeFormatController {

    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private Label sampleLabel;
    @FXML private TextField prefixField;
    @FXML private TextField formatField;
    @FXML private Button saveButton;

    private final CustomerCodeService customerCodeService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    public CustomerCodeFormatController(CustomerCodeService customerCodeService,
                                        SessionContext session, SceneRouter router, Errors errors) {
        this.customerCodeService = customerCodeService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        prefixField.textProperty().addListener((observable, previous, next) -> refreshSample());
        formatField.textProperty().addListener((observable, previous, next) -> refreshSample());
    }

    public void start() {
        CustomerCodeSetting setting = customerCodeService.current();
        prefixField.setText(setting.getCodePrefix());
        formatField.setText(setting.getCodeFormat());
        metaLabel.setText("The sample uses the name Testing Company and the next unused number.");
        hideAlert();
        saveButton.setDisable(!session.canEdit(ModuleCode.CUSTOMER));
        refreshSample();
    }

    private void refreshSample() {
        try {
            String sample = customerCodeService.sample(prefixField.getText(), formatField.getText());
            sampleLabel.setText(sample == null ? "—" : sample);
        } catch (RuntimeException invalid) {
            sampleLabel.setText("—");
        }
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            customerCodeService.update(prefixField.getText(), formatField.getText());
            router.showModule(ModuleCode.CUSTOMER);
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.CUSTOMER);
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
