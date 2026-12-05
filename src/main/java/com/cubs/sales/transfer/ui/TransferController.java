package com.cubs.sales.transfer.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.ModalController;
import com.cubs.sales.cashsale.CashSale;
import com.cubs.sales.document.DocumentLineItem;
import com.cubs.sales.quotation.Quotation;
import com.cubs.sales.transfer.TransferMode;
import com.cubs.sales.transfer.TransferService;
import javafx.beans.binding.Bindings;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.stage.Stage;
import javafx.util.converter.IntegerStringConverter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * CUBS_13 Transfer to Cash Sales.
 *
 * <p>Whole-bill mode fills every remaining quantity and locks the column; by-item mode lets the
 * administrator type a quantity per line. Either way the service re-validates, because the
 * dialog must not be the only thing standing between a bad number and the database.</p>
 */
@Component
public class TransferController implements ModalController {

    /** A row of the transfer table: the quotation line plus the quantity to move. */
    public static final class Row {
        private final DocumentLineItem line;
        private final IntegerProperty quantity = new SimpleIntegerProperty(0);

        Row(DocumentLineItem line) {
            this.line = line;
        }

        public DocumentLineItem line() {
            return line;
        }

        public IntegerProperty quantityProperty() {
            return quantity;
        }
    }

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private ComboBox<TransferMode> modeField;
    @FXML private TableView<Row> table;
    @FXML private TableColumn<Row, String> colLine;
    @FXML private TableColumn<Row, String> colDescription;
    @FXML private TableColumn<Row, String> colRemaining;
    @FXML private TableColumn<Row, Integer> colQuantity;
    @FXML private TableColumn<Row, String> colUnitPrice;
    @FXML private TableColumn<Row, String> colAmount;
    @FXML private Label totalLabel;
    @FXML private Label alertLabel;
    @FXML private Button confirmButton;

    private final TransferService transferService;
    private final Errors errors;

    private Stage stage;
    private Quotation quotation;
    private Runnable onCompleted = () -> {
    };

    public TransferController(TransferService transferService, Errors errors) {
        this.transferService = transferService;
        this.errors = errors;
    }

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    /** Called by the caller before the window is shown. */
    public void start(Quotation quotation, Runnable onCompleted) {
        this.quotation = quotation;
        this.onCompleted = onCompleted;

        titleLabel.setText("Transfer " + quotation.getDocumentNumber());
        subtitleLabel.setText("Choose how much of each line goes to a new cash sale. The quotation "
                + "keeps whatever is not transferred.");
        modeField.setValue(TransferMode.WHOLE);
        rebuildRows();
    }

    @FXML
    private void initialize() {
        modeField.setItems(FXCollections.observableArrayList(TransferMode.values()));
        modeField.setConverter(EnumLabels.of(TransferMode::label));
        modeField.valueProperty().addListener((observable, previous, next) -> rebuildRows());

        colLine.setCellValueFactory(cell -> new SimpleStringProperty(
                String.valueOf(cell.getValue().line().getLineNo())));
        colDescription.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().line().getDescription()));
        colRemaining.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.quantity(cell.getValue().line().getRemainingQty())));
        colUnitPrice.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.money(cell.getValue().line().getUnitPrice())));

        colQuantity.setCellValueFactory(cell -> cell.getValue().quantityProperty().asObject());
        colQuantity.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
        colQuantity.setOnEditCommit(event -> {
            Integer value = event.getNewValue() == null ? 0 : Math.max(0, event.getNewValue());
            event.getRowValue().quantityProperty().set(value);
            updateTotal();
        });

        colAmount.setCellValueFactory(cell -> Bindings.createStringBinding(
                () -> Formats.money(amountOf(cell.getValue())),
                cell.getValue().quantityProperty()));

        table.setEditable(true);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        updateTotal();
    }

    @FXML
    private void onCancel() {
        close();
    }

    @FXML
    private void onConfirm() {
        hideAlert();
        try {
            List<TransferService.Line> lines = requestedLines();
            CashSale sale = transferService.transfer(
                    quotation.getDocumentId(), modeField.getValue(), lines);

            Dialogs.info(owner(), "Transfer complete",
                    "Cash sale " + sale.getDocumentNumber() + " was created for "
                            + Formats.money(sale.getTotalAmount()) + ".");
            close();
            onCompleted.run();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    // ------------------------------------------------------------------ internals

    private void rebuildRows() {
        if (quotation == null) {
            return;
        }
        boolean whole = modeField.getValue() == TransferMode.WHOLE;

        List<Row> rows = quotation.getItems().stream()
                .map(line -> {
                    Row row = new Row(line);
                    row.quantityProperty().set(whole ? line.getRemainingQty() : 0);
                    row.quantityProperty().addListener((observable, previous, next) -> updateTotal());
                    return row;
                })
                .toList();

        table.setItems(FXCollections.observableArrayList(rows));
        table.setEditable(!whole);
        colQuantity.setEditable(!whole);
        updateTotal();
    }

    private void updateTotal() {
        BigDecimal total = table.getItems().stream()
                .map(this::amountOf)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        totalLabel.setText(Formats.money(total));
        confirmButton.setDisable(total.compareTo(BigDecimal.ZERO) <= 0);
    }

    private BigDecimal amountOf(Row row) {
        return row.line().getUnitPrice()
                .multiply(BigDecimal.valueOf(Math.max(0, row.quantityProperty().get())))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private List<TransferService.Line> requestedLines() {
        return table.getItems().stream()
                .filter(row -> row.quantityProperty().get() > 0)
                .map(row -> new TransferService.Line(
                        row.line().getLineItemId(), row.quantityProperty().get()))
                .toList();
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

    private void close() {
        if (stage != null) {
            stage.close();
        }
    }

    private javafx.stage.Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
