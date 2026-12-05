package com.cubs.masterdata.documentnumber.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.EnumLabels;
import com.cubs.masterdata.documentnumber.DocumentNumberFormat;
import com.cubs.masterdata.documentnumber.DocumentNumberService;
import com.cubs.masterdata.documentnumber.DocumentNumberSetting;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.ResetPeriod;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * CUBS_09 Manage Document Number.
 *
 * <p>The preview label recomputes as the administrator types, which is the "live next-number
 * preview" the design calls for and the fastest way to see that a format is wrong.</p>
 */
@Component
public class DocumentNumberController {

    @FXML private TableView<DocumentNumberSetting> table;
    @FXML private TableColumn<DocumentNumberSetting, String> colType;
    @FXML private TableColumn<DocumentNumberSetting, String> colPrefix;
    @FXML private TableColumn<DocumentNumberSetting, String> colFormat;
    @FXML private TableColumn<DocumentNumberSetting, String> colRunning;
    @FXML private TableColumn<DocumentNumberSetting, String> colReset;
    @FXML private TableColumn<DocumentNumberSetting, String> colStatus;
    @FXML private Button addButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private ComboBox<DocumentType> typeField;
    @FXML private TextField prefixField;
    @FXML private TextField formatField;
    @FXML private ComboBox<ResetPeriod> resetField;
    @FXML private Label previewLabel;
    @FXML private Button saveButton;

    private final DocumentNumberService documentNumberService;
    private final SessionContext session;
    private final Errors errors;

    private DocumentNumberSetting editing;

    public DocumentNumberController(DocumentNumberService documentNumberService,
                                    SessionContext session, Errors errors) {
        this.documentNumberService = documentNumberService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocType().label()));
        colPrefix.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocPrefix()));
        colFormat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getNumberFormat()));
        colRunning.setCellValueFactory(cell -> new SimpleStringProperty(
                Integer.toString(cell.getValue().getRunningNumber())));
        colReset.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getResetPeriod().label()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        typeField.setItems(FXCollections.observableArrayList(DocumentType.values()));
        typeField.setConverter(EnumLabels.of(DocumentType::label));
        resetField.setItems(FXCollections.observableArrayList(ResetPeriod.values()));
        resetField.setConverter(EnumLabels.of(ResetPeriod::label));

        // Live preview: any edit recomputes what the next number would look like.
        prefixField.textProperty().addListener((observable, previous, next) -> updatePreview());
        formatField.textProperty().addListener((observable, previous, next) -> updatePreview());

        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                loadIntoForm(selected);
            }
            updateActionState();
        });

        addButton.setDisable(!session.canAdd(ModuleCode.DOCUMENT_NUMBER));
        clearForm();
        refresh();
    }

    private void refresh() {
        List<DocumentNumberSetting> all = documentNumberService.all();
        table.setItems(FXCollections.observableArrayList(all));
        countLabel.setText(all.size() + (all.size() == 1 ? " format" : " formats"));
        updateActionState();
    }

    @FXML
    private void onAdd() {
        table.getSelectionModel().clearSelection();
        clearForm();
        prefixField.requestFocus();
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
            DocumentNumberService.Form form = new DocumentNumberService.Form(
                    typeField.getValue(), prefixField.getText(), formatField.getText(),
                    resetField.getValue());

            if (editing == null) {
                documentNumberService.create(form);
            } else {
                documentNumberService.update(editing.getSettingId(), form);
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
        DocumentNumberSetting selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate document number",
                "Deactivate the format for " + selected.getDocType().label() + "?\n\n"
                        + "Documents already issued keep their numbers. No new document of this type "
                        + "can be created until an active format exists.")) {
            return;
        }
        try {
            documentNumberService.deactivate(selected.getSettingId());
            table.getSelectionModel().clearSelection();
            clearForm();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate document number", errors.describe(failure));
        }
    }

    private void loadIntoForm(DocumentNumberSetting setting) {
        editing = setting;
        formTitle.setText("Format: " + setting.getDocType().label());
        typeField.setValue(setting.getDocType());
        typeField.setDisable(true);
        prefixField.setText(setting.getDocPrefix());
        formatField.setText(setting.getNumberFormat());
        resetField.setValue(setting.getResetPeriod());
        updatePreview();
        hideAlert();
        updateActionState();
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("New document number");
        typeField.setDisable(false);
        typeField.setValue(null);
        prefixField.clear();
        formatField.clear();
        resetField.setValue(ResetPeriod.MONTHLY);
        updatePreview();
        hideAlert();
        updateActionState();
    }

    private void updatePreview() {
        String format = formatField.getText();
        String prefix = prefixField.getText();

        if (format == null || format.isBlank()) {
            previewLabel.setText("—");
            return;
        }
        List<String> problems = DocumentNumberFormat.validate(format);
        if (!problems.isEmpty()) {
            previewLabel.setText(problems.get(0));
            previewLabel.getStyleClass().remove("preview-number-ok");
            if (!previewLabel.getStyleClass().contains("preview-number-error")) {
                previewLabel.getStyleClass().add("preview-number-error");
            }
            return;
        }
        previewLabel.getStyleClass().remove("preview-number-error");
        if (!previewLabel.getStyleClass().contains("preview-number-ok")) {
            previewLabel.getStyleClass().add("preview-number-ok");
        }
        previewLabel.setText(documentNumberService.previewFormat(format, prefix));
    }

    private void updateActionState() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.DOCUMENT_NUMBER));
        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.DOCUMENT_NUMBER)
                : !session.canEdit(ModuleCode.DOCUMENT_NUMBER));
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
