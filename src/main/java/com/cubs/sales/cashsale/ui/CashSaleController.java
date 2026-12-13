package com.cubs.sales.cashsale.ui;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.TableFilters;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.SceneRouter;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.cashsale.CashSaleService;
import com.cubs.sales.document.SalesDocumentStatus;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_04 Open Cash Sales: the list page. Editing and printing live on the form. */
@Component
public class CashSaleController {

    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<CashSale> table;
    @FXML private TableColumn<CashSale, String> colNumber;
    @FXML private TableColumn<CashSale, String> colDate;
    @FXML private TableColumn<CashSale, String> colCustomer;
    @FXML private TableColumn<CashSale, String> colTotal;
    @FXML private TableColumn<CashSale, String> colOutstanding;
    @FXML private TableColumn<CashSale, String> colStatus;
    @FXML private Button newButton;
    @FXML private Button openButton;
    @FXML private Label countLabel;

    private final CashSaleService cashSaleService;
    private final SessionContext session;
    private final SceneRouter router;

    public CashSaleController(CashSaleService cashSaleService, SessionContext session, SceneRouter router) {
        this.cashSaleService = cashSaleService;
        this.session = session;
        this.router = router;
    }

    @FXML
    private void initialize() {
        TableFilters.install(table);
        colNumber.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDocumentNumber()));
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.date(cell.getValue().getDocumentDate())));
        colCustomer.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().displayCustomerName()));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getTotalAmount())));
        colOutstanding.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getOutstandingAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES,
                SalesDocumentStatus.CASH_SALES.name(),
                SalesDocumentStatus.PARTIALLY_PAID.name(),
                SalesDocumentStatus.PAID.name()));
        statusFilter.setValue(ALL_STATUSES);
        statusFilter.setConverter(EnumLabels.forName(name -> SalesDocumentStatus.valueOf(name).label()));
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<CashSale>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        newButton.setDisable(!session.canAdd(ModuleCode.CASH_SALES));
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

        List<CashSale> found = cashSaleService.search(searchField.getText(), status, false);
        TableFilters.setItems(table, found);
        countLabel.setText(found.size() + (found.size() == 1 ? " cash sale" : " cash sales"));
        updateActions();
    }

    @FXML
    private void onNew() {
        CashSaleFormController form = router.showView("/fxml/cash-sale-form.fxml",
                "New cash sale", "Create a cash sale");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        CashSale selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        CashSale full = cashSaleService.load(selected.getDocumentId());
        CashSaleFormController form = router.showView("/fxml/cash-sale-form.fxml",
                "Cash sale " + selected.getDocumentNumber(), selected.displayCustomerName());
        form.startEdit(full);
    }

    private void updateActions() {
        openButton.setDisable(table.getSelectionModel().getSelectedItem() == null);
    }
}
