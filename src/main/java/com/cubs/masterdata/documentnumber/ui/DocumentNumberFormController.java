package com.cubs.masterdata.documentnumber.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.documentnumber.DocumentNumberService;
import com.cubs.masterdata.documentnumber.DocumentNumberSetting;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.ResetPeriod;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/** CUBS_09 Manage Document Number, as a dedicated page. */
@Component
public class DocumentNumberFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private ComboBox<DocumentType> typeField;
    @FXML private TextField prefixField;
    @FXML private TextField formatField;
    @FXML private ComboBox<ResetPeriod> resetField;
    @FXML private Label previewLabel;
    @FXML private Button saveButton;

    private final DocumentNumberService documentNumberService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    private DocumentNumberSetting editing;

    public DocumentNumberFormController(DocumentNumberService documentNumberService,
                                        SessionContext session, SceneRouter router, Errors errors) {
        this.documentNumberService = documentNumberService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        typeField.setItems(FXCollections.observableArrayList(DocumentType.values()));
        typeField.setConverter(EnumLabels.of(DocumentType::label));
        resetField.setItems(FXCollections.observableArrayList(ResetPeriod.values()));
        resetField.setConverter(EnumLabels.of(ResetPeriod::label));

        formatField.textProperty().addListener((observable, previous, next) -> refreshPreview());
        prefixField.textProperty().addListener((observable, previous, next) -> refreshPreview());
    }

    /** Keeps the shell header in step with the record on screen. */
    private void refreshHeader() {
        String title = titleLabel == null ? "" : titleLabel.getText();
        String detail = subtitleLabel == null ? "" : subtitleLabel.getText();
        router.updateHeader(title, detail);
    }
    public void startNew() {
        editing = null;
        titleLabel.setText("New number format");
        subtitleLabel.setText("How the next document of this type will be numbered.");
        typeField.setValue(null);
        typeField.setDisable(false);
        prefixField.clear();
        formatField.setText("{PREFIX}-{YYYY}{MM}-{SEQ:4}");
        resetField.setValue(ResetPeriod.MONTHLY);
        metaLabel.setText("");
        refreshPreview();
        hideAlert();
        saveButton.setDisable(!session.canAdd(ModuleCode.DOCUMENT_NUMBER));
        refreshHeader();
    }

    public void startEdit(DocumentNumberSetting setting) {
        editing = setting;
        titleLabel.setText("Format for " + setting.getDocType().label());
        subtitleLabel.setText("The next number follows this format; numbers already issued are not renumbered.");
        typeField.setValue(setting.getDocType());
        typeField.setDisable(true);
        prefixField.setText(setting.getDocPrefix());
        formatField.setText(setting.getNumberFormat());
        resetField.setValue(setting.getResetPeriod());
        metaLabel.setText("Status " + setting.getStatus().label()
                + "  ·  next number " + setting.getRunningNumber());
        refreshPreview();
        hideAlert();
        saveButton.setDisable(!session.canEdit(ModuleCode.DOCUMENT_NUMBER));
        refreshHeader();
    }

    private void refreshPreview() {
        if (previewLabel == null) {
            return;
        }
        try {
            previewLabel.setText(documentNumberService.previewFormat(
                    formatField.getText(), prefixField.getText()));
        } catch (RuntimeException invalid) {
            previewLabel.setText("—");
        }
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            DocumentNumberService.Form form = new DocumentNumberService.Form(
                    typeField.getValue(), prefixField.getText(), formatField.getText(),
                    resetField.getValue());

            if (editing == null) {
                documentNumberService.create(form);
            } else {
                documentNumberService.update(editing.getSettingId(), form);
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
        router.showModule(ModuleCode.DOCUMENT_NUMBER);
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
