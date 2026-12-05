package com.cubs.masterdata.paymenttype.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_08 Manage Payment Type. */
@Component
public class PaymentTypeListController {

    @FXML private TableView<PaymentType> table;
    @FXML private TableColumn<PaymentType, String> colCode;
    @FXML private TableColumn<PaymentType, String> colName;
    @FXML private TableColumn<PaymentType, String> colDescription;
    @FXML private TableColumn<PaymentType, String> colStatus;
    @FXML private Button addButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private TextField codeField;
    @FXML private TextField nameField; @FXML private TextArea descriptionField;
    @FXML private Button saveButton;

    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final Errors errors;

    private PaymentType editing;

    public PaymentTypeListController(PaymentTypeService paymentTypeService, SessionContext session, Errors errors) {
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTypeName()));
        colDescription.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDescription()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                loadIntoForm(selected);
            }
            updateActionState();
        });

        addButton.setDisable(!session.canAdd(ModuleCode.PAYMENT_TYPE));
        clearForm();
        refresh();
    }

    private void refresh() {
        List<PaymentType> all = paymentTypeService.all();
        table.setItems(FXCollections.observableArrayList(all));
        countLabel.setText(all.size() + (all.size() == 1 ? " type" : " types"));
        updateActionState();
    }

    @FXML
    private void onAdd() {
        table.getSelectionModel().clearSelection();
        clearForm();
        codeField.requestFocus();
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
            PaymentTypeService.Form form = new PaymentTypeService.Form(
                    codeField.getText(), nameField.getText(), descriptionField.getText());

            if (editing == null) {
                paymentTypeService.create(form);
            } else {
                paymentTypeService.update(editing.getPaymentTypeId(), form);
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
        PaymentType selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate payment type",
                "Deactivate '" + selected.getTypeName() + "'?\n\n"
                        + "It is no longer offered at knockoff, but payments that already use it keep "
                        + "showing it.")) {
            return;
        }
        try {
            paymentTypeService.deactivate(selected.getPaymentTypeId());
            table.getSelectionModel().clearSelection();
            clearForm();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate payment type", errors.describe(failure));
        }
    }

    private void loadIntoForm(PaymentType type) {
        editing = type;
        formTitle.setText("Payment type: " + type.getCode());
        codeField.setText(type.getCode());
        nameField.setText(type.getTypeName());
        descriptionField.setText(type.getDescription());
        hideAlert();
        updateActionState();
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("New payment type");
        codeField.clear();
        nameField.clear();
        descriptionField.clear();
        hideAlert();
        updateActionState();
    }

    private void updateActionState() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.PAYMENT_TYPE));
        updateSaveState();
    }
    private void updateSaveState() {
        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.PAYMENT_TYPE)
                : !session.canEdit(ModuleCode.PAYMENT_TYPE));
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
