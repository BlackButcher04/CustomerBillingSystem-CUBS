package com.cubs.masterdata.documentnumber.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.documentnumber.DocumentNumberService;
import com.cubs.masterdata.documentnumber.DocumentNumberSetting;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.ResetPeriod;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.VBox;
import javafx.util.converter.IntegerStringConverter;
import org.springframework.stereotype.Component;

/** CUBS_09 Manage Document Number, as a dedicated page. */
@Component
public class DocumentNumberFormController {

    /** Which cell of a number-set row an edit came from. */
    private enum Field {
        YEAR, MONTH, NEXT
    }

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

    /** The number-set grid. Hidden for a format that has not been saved yet, because it has no
     *  periods to show until it exists. */
    @FXML private VBox counterCard;
    @FXML private TableView<DocumentNumberService.CounterRow> counterTable;
    @FXML private TableColumn<DocumentNumberService.CounterRow, Integer> colYear;
    @FXML private TableColumn<DocumentNumberService.CounterRow, Integer> colMonth;
    @FXML private TableColumn<DocumentNumberService.CounterRow, Integer> colNext;
    @FXML private TableColumn<DocumentNumberService.CounterRow, String> colSample;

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

        initialiseNumberSets();
    }

    private void initialiseNumberSets() {
        if (counterTable == null) {
            return;
        }
        colYear.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().year()));
        colMonth.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().month()));
        colNext.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().nextNumber()));
        colSample.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().sample()));

        counterTable.setEditable(true);
        colYear.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
        colMonth.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
        colNext.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
        // The sample is derived from the three editable cells, so it is never typed into.
        colSample.setEditable(false);

        colYear.setOnEditCommit(event -> commit(event, Field.YEAR));
        colMonth.setOnEditCommit(event -> commit(event, Field.MONTH));
        colNext.setOnEditCommit(event -> commit(event, Field.NEXT));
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
        showNumberSets(false);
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

        // A yearly format counts once a year, so its rows have no month to edit.
        colMonth.setEditable(setting.getResetPeriod() == ResetPeriod.MONTHLY);
        showNumberSets(true);
        reloadNumberSets();
        refreshHeader();
    }

    private void showNumberSets(boolean visible) {
        if (counterCard == null) {
            return;
        }
        counterCard.setVisible(visible);
        counterCard.setManaged(visible);
        if (!visible && counterTable != null) {
            counterTable.setItems(FXCollections.observableArrayList());
        }
    }

    private void reloadNumberSets() {
        if (counterTable == null || editing == null) {
            return;
        }
        counterTable.setItems(FXCollections.observableArrayList(
                documentNumberService.counters(editing.getSettingId())));
    }

    private void commit(TableColumn.CellEditEvent<DocumentNumberService.CounterRow, Integer> event,
                        Field field) {
        if (editing == null) {
            return;
        }
        DocumentNumberService.CounterRow row = event.getRowValue();
        Integer value = event.getNewValue();
        try {
            int year = field == Field.YEAR ? required(value, "The year") : row.year();
            Integer month = field == Field.MONTH ? value : row.month();
            int next = field == Field.NEXT ? required(value, "The next number") : row.nextNumber();

            documentNumberService.updateCounter(editing.getSettingId(),
                    new DocumentNumberService.CounterEdit(row.counterId(), year, month, next));

            hideAlert();
            reloadNumberSets();
        } catch (CubsException refusal) {
            // The cell goes back to the stored value; the reason stays on screen.
            showAlert(errors.describe(refusal));
            counterTable.refresh();
            reloadNumberSets();
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
            counterTable.refresh();
            reloadNumberSets();
        }
    }

    private int required(Integer value, String what) {
        if (value == null) {
            throw new CubsException(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID, what + " is required.");
        }
        return value;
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
