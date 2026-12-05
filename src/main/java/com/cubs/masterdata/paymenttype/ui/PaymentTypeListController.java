package com.cubs.masterdata.paymenttype.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.paymenttype.PaymentType;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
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

/** CUBS_08 Manage Payment Type: the list page. */
@Component
public class PaymentTypeListController {

    @FXML private TableView<PaymentType> table;
    @FXML private TableColumn<PaymentType, String> colCode;
    @FXML private TableColumn<PaymentType, String> colName;
    @FXML private TableColumn<PaymentType, String> colDescription;
    @FXML private TableColumn<PaymentType, String> colStatus;
    @FXML private Button addButton;
    @FXML private Button openButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    private final PaymentTypeService paymentTypeService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    public PaymentTypeListController(PaymentTypeService paymentTypeService, SessionContext session,
                                     SceneRouter router, Errors errors) {
        this.paymentTypeService = paymentTypeService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTypeName()));
        colDescription.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getDescription() == null ? "" : cell.getValue().getDescription()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<PaymentType>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        addButton.setDisable(!session.canAdd(ModuleCode.PAYMENT_TYPE));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        List<PaymentType> all = paymentTypeService.all();
        table.setItems(FXCollections.observableArrayList(all));
        countLabel.setText(all.size() + (all.size() == 1 ? " payment type" : " payment types"));
        updateActions();
    }

    @FXML
    private void onNew() {
        PaymentTypeFormController form = router.showView("/fxml/payment-type-form.fxml",
                "New payment type", "Create a payment method");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        PaymentType selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        PaymentTypeFormController form = router.showView("/fxml/payment-type-form.fxml",
                "Payment type " + selected.getCode(), selected.getTypeName());
        form.startEdit(selected);
    }

    @FXML
    private void onDeactivate() {
        PaymentType selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate payment type",
                "Deactivate '" + selected.getTypeName() + "'?\n\n"
                        + "It leaves the list offered at knockoff, but payments that used it keep reading correctly.")) {
            return;
        }
        try {
            paymentTypeService.deactivate(selected.getPaymentTypeId());
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate payment type", errors.describe(failure));
        }
    }

    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        openButton.setDisable(!hasSelection);
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.PAYMENT_TYPE));
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
