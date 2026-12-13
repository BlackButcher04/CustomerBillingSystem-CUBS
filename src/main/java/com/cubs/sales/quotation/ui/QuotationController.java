package com.cubs.sales.quotation.ui;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.TableFilters;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.Modals;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.SceneRouter;
import com.cubs.sales.document.SalesDocumentStatus;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.quotation.QuotationService;
import com.cubs.sales.transfer.ui.TransferController;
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

/** CUBS_03 Open Quotation: the list page. Editing, printing and transfer live on the form. */
@Component
public class QuotationController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Quotation> table;
    @FXML private TableColumn<Quotation, String> colNumber;
    @FXML private TableColumn<Quotation, String> colDate;
    @FXML private TableColumn<Quotation, String> colCustomer;
    @FXML private TableColumn<Quotation, String> colRef;
    @FXML private TableColumn<Quotation, String> colTotal;
    @FXML private TableColumn<Quotation, String> colStatus;
    @FXML private Button newButton;
    @FXML private Button openButton;
    @FXML private Button transferButton;
    @FXML private Label countLabel;

    private final QuotationService quotationService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Modals modals;

    public QuotationController(QuotationService quotationService, SessionContext session,
                               SceneRouter router, Modals modals) {
        this.quotationService = quotationService;
        this.session = session;
        this.router = router;
        this.modals = modals;
    }

    @FXML
    private void initialize() {
        TableFilters.install(table);
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getDocumentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().displayCustomerName()));
        colRef.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getRef1() == null ? "" : cell.getValue().getRef1()));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getTotalAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES,
                SalesDocumentStatus.QUOTATION.name(),
                SalesDocumentStatus.PARTIALLY_TRANSFERRED.name(),
                SalesDocumentStatus.TRANSFERRED.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.setConverter(EnumLabels.forName(name -> SalesDocumentStatus.valueOf(name).label()));
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<Quotation>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        newButton.setDisable(!session.canAdd(ModuleCode.QUOTATION));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        SalesDocumentStatus status = ALL_STATUSES.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null
                : SalesDocumentStatus.valueOf(statusFilter.getValue());

        List<Quotation> found = quotationService.search(searchField.getText(), status, false);
        TableFilters.setItems(table, found);
        countLabel.setText(found.size() + (found.size() == 1 ? " quotation" : " quotations"));
        updateActions();
    }

    @FXML
    private void onNew() {
        QuotationFormController form = router.showView("/fxml/quotation-form.fxml",
                "New quotation", "Create a quotation");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        Quotation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Quotation full = quotationService.load(selected.getDocumentId());
        QuotationFormController form = router.showView("/fxml/quotation-form.fxml",
                "Quotation " + selected.getDocumentNumber(), selected.displayCustomerName());
        form.startEdit(full);
    }

    /** CUBS_03 A-3: transfer the selected quotation, whole or by item, to a cash sale. */
    @FXML
    private void onTransfer() {
        Quotation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Quotation fresh = quotationService.load(selected.getDocumentId());
        modals.open(owner(), "/fxml/transfer.fxml", "Transfer to Cash Sales",
                (TransferController controller) -> controller.start(fresh, this::refresh));
        refresh();
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
    private void updateActions() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        openButton.setDisable(!hasSelection);
        transferButton.setDisable(!hasSelection || !session.canAdd(ModuleCode.CASH_SALES));
    }
}
