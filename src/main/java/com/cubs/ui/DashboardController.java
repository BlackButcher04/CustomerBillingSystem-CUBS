package com.cubs.ui;

import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.ModuleCode;
import com.cubs.domain.security.Role;
import com.cubs.security.SessionContext;
import com.cubs.service.DashboardService;
import com.cubs.service.DashboardSnapshot;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalTime;
import java.util.Locale;

@Component
public class DashboardController {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    private final DashboardService dashboardService;
    private final SessionContext session;

    @FXML
    private Label welcomeLabel;

    @FXML
    private Label roleLabel;

    @FXML
    private Label customerCountLabel;

    @FXML
    private Label quotationCountLabel;

    @FXML
    private Label cashSaleCountLabel;

    @FXML
    private Label outstandingLabel;

    @FXML
    private Label attentionLabel;

    @FXML
    private VBox recentBox;

    @FXML
    private Button refreshButton;

    public DashboardController(DashboardService dashboardService, SessionContext session) {
        this.dashboardService = dashboardService;
        this.session = session;
    }

    @FXML
    public void initialize() {
        AppUser user = session.getUser();
        if (user != null) {
            welcomeLabel.setText(greeting() + ", " + firstName(user.getFullName()) + ".");
            roleLabel.setText(user.getRole() == Role.ADMIN ? "Administrator" : "User");
        }
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        refreshButton.setDisable(true);
        recentBox.getChildren().setAll(note("Loading recent documents…"));

        Task<DashboardSnapshot> task = new Task<>() {
            @Override
            protected DashboardSnapshot call() {
                return dashboardService.load();
            }
        };

        task.setOnSucceeded(event -> {
            refreshButton.setDisable(false);
            render(task.getValue());
        });
        task.setOnFailed(event -> {
            refreshButton.setDisable(false);
            log.error("Could not load dashboard", task.getException());
            customerCountLabel.setText("—");
            quotationCountLabel.setText("—");
            cashSaleCountLabel.setText("—");
            outstandingLabel.setText("—");
            attentionLabel.setText("—");
            recentBox.getChildren().setAll(note("Could not load dashboard data."));
        });

        Thread worker = new Thread(task, "cubs-dashboard");
        worker.setDaemon(true);
        worker.start();
    }

    private void render(DashboardSnapshot snapshot) {
        customerCountLabel.setText(Long.toString(snapshot.activeCustomers()));
        quotationCountLabel.setText(Long.toString(snapshot.openQuotations()));
        cashSaleCountLabel.setText(Long.toString(snapshot.cashSales()));
        outstandingLabel.setText(money(snapshot.outstanding()));
        attentionLabel.setText(Long.toString(snapshot.needsAttention()));

        recentBox.getChildren().clear();
        if (snapshot.recentDocuments().isEmpty()) {
            recentBox.getChildren().add(note("No sales documents yet. Create your first quotation to get started."));
            return;
        }

        for (DashboardSnapshot.RecentDocument document : snapshot.recentDocuments()) {
            recentBox.getChildren().add(recentRow(document));
        }
    }

    private HBox recentRow(DashboardSnapshot.RecentDocument document) {
        Label number = new Label(document.documentNumber());
        number.getStyleClass().add("recent-doc");

        Label customer = new Label(document.customerName()
                + (document.documentDate() == null ? "" : "  ·  " + document.documentDate()));
        customer.getStyleClass().add("recent-meta");

        VBox left = new VBox(3, number, customer);
        HBox.setHgrow(left, Priority.ALWAYS);

        Label amount = new Label(money(document.totalAmount()));
        amount.getStyleClass().add("recent-amount");

        Label status = new Label(statusText(document.status()));
        status.getStyleClass().addAll("badge", "badge-" + document.status().toLowerCase(Locale.ROOT).replace('_', '-'));

        VBox right = new VBox(4, amount, status);
        right.setAlignment(Pos.CENTER_RIGHT);

        HBox row = new HBox(12, left, right);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("recent-row");
        return row;
    }

    @FXML
    private void onNewQuotation() {
        comingSoon("Quotation entry is part of Phase 3.");
    }

    @FXML
    private void onNewCashSale() {
        comingSoon("Cash sales are part of Phase 3.");
    }

    @FXML
    private void onNewPayment() {
        comingSoon("Knockoff payments are part of Phase 4.");
    }

    private void comingSoon(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("CUBS");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Label note(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("empty-note");
        label.setWrapText(true);
        return label;
    }

    private String greeting() {
        int hour = LocalTime.now().getHour();
        if (hour < 12) {
            return "Good morning";
        }
        if (hour < 18) {
            return "Good afternoon";
        }
        return "Good evening";
    }

    private String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "there";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[0];
    }

    private String money(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("#,##0.00");
        return "RM " + format.format(value == null ? BigDecimal.ZERO : value);
    }

    private String statusText(String status) {
        return switch (status) {
            case "QUOTATION" -> "Quotation";
            case "PARTIALLY_TRANSFERRED" -> "Partially Transferred";
            case "TRANSFERRED" -> "Transferred";
            case "CASH_SALES" -> "Cash Sales";
            case "PARTIALLY_PAID" -> "Partially Paid";
            case "PAID" -> "Paid";
            default -> status;
        };
    }
}
