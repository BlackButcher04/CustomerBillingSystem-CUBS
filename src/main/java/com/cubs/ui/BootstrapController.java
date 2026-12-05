package com.cubs.ui;

import com.cubs.service.CheckItem;
import com.cubs.service.SystemCheckService;
import com.cubs.service.SystemStatus;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

@Component
public class BootstrapController {

    private final SystemCheckService systemCheckService;

    @FXML
    private Label summaryLabel;

    @FXML
    private Label environmentLabel;

    @FXML
    private VBox statusBox;

    @FXML
    private Button refreshButton;

    public BootstrapController(SystemCheckService systemCheckService) {
        this.systemCheckService = systemCheckService;
    }

    @FXML
    public void initialize() {
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    @FXML
    private void onExit() {
        Platform.exit();
    }

    private void refresh() {
        refreshButton.setDisable(true);
        summaryLabel.setText("Running foundation checks…");
        summaryLabel.getStyleClass().removeAll("success-text", "danger-text");
        environmentLabel.setText("Java " + System.getProperty("java.version", "21")
                + "  ·  JavaFX " + AppInfo.JAVAFX_VERSION
                + "  ·  Firebird 5.0.4");

        statusBox.getChildren().setAll(row("Checking local services", "Please wait", true));

        Task<SystemStatus> task = new Task<>() {
            @Override
            protected SystemStatus call() {
                return systemCheckService.run();
            }
        };

        task.setOnSucceeded(event -> {
            refreshButton.setDisable(false);
            render(task.getValue());
        });
        task.setOnFailed(event -> {
            refreshButton.setDisable(false);
            renderError(task.getException());
        });

        Thread worker = new Thread(task, "cubs-system-check");
        worker.setDaemon(true);
        worker.start();
    }

    private void render(SystemStatus status) {
        summaryLabel.setText(status.allOk()
                ? "All foundation checks passed."
                : "One or more checks need attention.");
        summaryLabel.getStyleClass().add(status.allOk() ? "success-text" : "danger-text");

        environmentLabel.setText("Java " + status.javaVersion()
                + "  ·  JavaFX " + status.javaFxVersion()
                + "  ·  Firebird " + status.firebirdVersion());

        statusBox.getChildren().clear();
        for (CheckItem check : status.checks()) {
            statusBox.getChildren().add(row(check.label(), check.value(), check.ok()));
        }
    }

    private void renderError(Throwable throwable) {
        summaryLabel.setText("The foundation check could not run.");
        summaryLabel.getStyleClass().add("danger-text");

        Throwable root = throwable;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();

        statusBox.getChildren().setAll(row("Unexpected error", message, false));
    }

    private HBox row(String label, String value, boolean ok) {
        Region dot = new Region();
        dot.getStyleClass().addAll("status-dot", ok ? "status-dot-ok" : "status-dot-bad");

        Label name = new Label(label);
        name.getStyleClass().add("status-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label result = new Label(value);
        result.getStyleClass().add("status-value");

        HBox row = new HBox(10, dot, name, spacer, result);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("status-row");
        return row;
    }
}
