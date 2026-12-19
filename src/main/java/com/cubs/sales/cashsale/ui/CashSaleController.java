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
    @FXML private TableView<CashSale> table;
    @FXML private TableColumn<CashSale, String> colNumber;
    @FXML private TableColumn<CashSale, String> colDate;
    @FXML private TableColumn<CashSale, String> colCustomer;
    @FXML private TableColumn<CashSale, String> colRef1;
    @FXML private TableColumn<CashSale, String> colRef2;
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
        colRef1.setCellValueFactory(cell -> new SimpleStringProperty(
                text(cell.getValue().getRef1())));
        colRef2.setCellValueFactory(cell -> new SimpleStringProperty(
                text(cell.getValue().getRef2())));
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getTotalAmount())));
        colOutstanding.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.amount(cell.getValue().getOutstandingAmount())));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));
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
        List<CashSale> found = cashSaleService.search(null, null, false);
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

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
