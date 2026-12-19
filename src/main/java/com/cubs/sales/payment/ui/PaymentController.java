package com.cubs.sales.payment.ui;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.TableFilters;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.SceneRouter;
import com.cubs.sales.payment.Payment;
import com.cubs.sales.payment.PaymentService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_05 Knockoff Payment: the list page. The knock-off grid lives on the form. */
@Component
public class PaymentController {
    @FXML private TableView<Payment> table;
    @FXML private TableColumn<Payment, String> colNumber;
    @FXML private TableColumn<Payment, String> colDate;
    @FXML private TableColumn<Payment, String> colCustomer;
    @FXML private TableColumn<Payment, String> colType;
    @FXML private TableColumn<Payment, String> colAmount;
    @FXML private TableColumn<Payment, String> colStatus;
    @FXML private Button newButton;
    @FXML private Button openButton;
    @FXML private Label countLabel;

    private final PaymentService paymentService;
    private final SessionContext session;
    private final SceneRouter router;

    public PaymentController(PaymentService paymentService, SessionContext session, SceneRouter router) {
        this.paymentService = paymentService;
        this.session = session;
        this.router = router;
    }

    @FXML
    private void initialize() {
        TableFilters.install(table);
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getPaymentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getCustomer().getCustomerName()));
        colType.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getPaymentType().getTypeName()));
        colAmount.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().statusLabel()));

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<Payment>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        newButton.setDisable(!session.canAdd(ModuleCode.PAYMENT));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        List<Payment> found = paymentService.search(null, null, null);
        TableFilters.setItems(table, found);
        countLabel.setText(found.size() + (found.size() == 1 ? " payment" : " payments"));
        updateActions();
    }

    @FXML
    private void onNew() {
        PaymentFormController form = router.showView("/fxml/payment-form.fxml",
                "New payment", "Record a payment and knock off bills");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        Payment selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Payment full = paymentService.load(selected.getPaymentId());
        PaymentFormController form = router.showView("/fxml/payment-form.fxml",
                "Payment " + selected.getDocumentNumber(), selected.getCustomer().getCustomerName());
        form.startEdit(full);
    }

    private void updateActions() {
        openButton.setDisable(table.getSelectionModel().getSelectedItem() == null);
    }
}
