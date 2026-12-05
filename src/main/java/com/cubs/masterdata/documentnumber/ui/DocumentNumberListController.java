package com.cubs.masterdata.documentnumber.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.documentnumber.DocumentNumberService;
import com.cubs.masterdata.documentnumber.DocumentNumberSetting;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_09 Manage Document Number: the list page. */
@Component
public class DocumentNumberListController {

    @FXML private TableView<DocumentNumberSetting> table;
    @FXML private TableColumn<DocumentNumberSetting, String> colType;
    @FXML private TableColumn<DocumentNumberSetting, String> colPrefix;
    @FXML private TableColumn<DocumentNumberSetting, String> colFormat;
    @FXML private TableColumn<DocumentNumberSetting, String> colRunning;
    @FXML private TableColumn<DocumentNumberSetting, String> colReset;
    @FXML private TableColumn<DocumentNumberSetting, String> colStatus;
    @FXML private Button addButton;
    @FXML private Button openButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    private final DocumentNumberService documentNumberService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    public DocumentNumberListController(DocumentNumberService documentNumberService,
                                        SessionContext session, SceneRouter router, Errors errors) {
        this.documentNumberService = documentNumberService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocType().label()));
        colPrefix.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocPrefix()));
        colFormat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getNumberFormat()));
        colRunning.setCellValueFactory(cell -> new SimpleStringProperty(
                String.valueOf(cell.getValue().getRunningNumber())));
        colReset.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getResetPeriod().label()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<DocumentNumberSetting>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        addButton.setDisable(!session.canAdd(ModuleCode.DOCUMENT_NUMBER));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        List<DocumentNumberSetting> all = documentNumberService.all();
        table.setItems(FXCollections.observableArrayList(all));
        countLabel.setText(all.size() + (all.size() == 1 ? " format" : " formats"));
        updateActions();
    }

    @FXML
    private void onNew() {
        DocumentNumberFormController form = router.showView("/fxml/document-number-form.fxml",
                "New number format", "Choose a document type and its format");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        DocumentNumberSetting selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        DocumentNumberFormController form = router.showView("/fxml/document-number-form.fxml",
                "Number format", selected.getDocType().label());
        form.startEdit(selected);
    }

    @FXML
    private void onDeactivate() {
        DocumentNumberSetting selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate format",
                "Deactivate the format for " + selected.getDocType().label() + "?\n\n"
                        + "No new document of that type can be numbered until a format is active again.")) {
            return;
        }
        try {
            documentNumberService.deactivate(selected.getSettingId());
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate format", errors.describe(failure));
        }
    }

    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        openButton.setDisable(!hasSelection);
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.DOCUMENT_NUMBER));
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
