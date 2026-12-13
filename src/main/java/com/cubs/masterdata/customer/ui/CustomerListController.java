package com.cubs.masterdata.customer.ui;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.TableFilters;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.SceneRouter;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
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
 * CUBS_02 Manage Customer: the list page.
 *
 * <p>Creating and editing moved to their own page, so this screen is only a register: search,
 * filter, open a record, deactivate one.</p>
 */
@Component
public class CustomerListController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Customer> table;
    @FXML private TableColumn<Customer, String> colName;
    @FXML private TableColumn<Customer, String> colPhone;
    @FXML private TableColumn<Customer, String> colAttention;
    @FXML private TableColumn<Customer, String> colEmail;
    @FXML private TableColumn<Customer, String> colStatus;
    @FXML private Button addButton;
    @FXML private Button editButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    private final CustomerService customerService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    public CustomerListController(CustomerService customerService, SessionContext session,
                                  SceneRouter router, Errors errors) {
        this.customerService = customerService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        TableFilters.install(table);
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colPhone.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getPhone()));
        colAttention.setCellValueFactory(cell -> new SimpleStringProperty(nullToEmpty(cell.getValue().getAttention())));
        colEmail.setCellValueFactory(cell -> new SimpleStringProperty(nullToEmpty(cell.getValue().getEmail())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES, RecordStatus.ACTIVE.name(), RecordStatus.INACTIVE.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());

        // Opening a record by double-click is the habit the legacy screens encouraged.
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<Customer>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onEdit();
                }
            });
            return row;
        });

        addButton.setDisable(!session.canAdd(ModuleCode.CUSTOMER));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        RecordStatus status = ALL_STATUSES.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null
                : RecordStatus.valueOf(statusFilter.getValue());

        List<Customer> found = customerService.search(searchField.getText(), status);
        TableFilters.setItems(table, found);
        countLabel.setText(found.size() + (found.size() == 1 ? " customer" : " customers"));
        updateActions();
    }

    @FXML
    private void onNew() {
        CustomerFormController form = router.showView("/fxml/customer-form.fxml",
                "New customer", "Create a customer");
        form.onSaved(saved -> router.showModule(ModuleCode.CUSTOMER));
        form.onCancel(() -> router.showModule(ModuleCode.CUSTOMER));
        form.startNew();
    }

    @FXML
    private void onEdit() {
        Customer selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        CustomerFormController form = router.showView("/fxml/customer-form.fxml",
                "Edit customer", selected.getCustomerName());
        form.onSaved(saved -> router.showModule(ModuleCode.CUSTOMER));
        form.onCancel(() -> router.showModule(ModuleCode.CUSTOMER));
        form.startEdit(selected);
    }

    @FXML
    private void onDeactivate() {
        Customer selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate customer",
                "Deactivate '" + selected.getCustomerName() + "'?\n\n"
                        + "The customer leaves the active list but the record is kept for the "
                        + "documents and audit records that refer to it.")) {
            return;
        }
        try {
            customerService.deactivate(selected.getCustomerId());
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate customer", errors.describe(failure));
        }
    }

    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        editButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.CUSTOMER));
        deactivateButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.CUSTOMER));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
