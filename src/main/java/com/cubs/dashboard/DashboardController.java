package com.cubs.dashboard;

import com.cubs.core.diagnostics.SchemaHealth;
import com.cubs.core.diagnostics.SchemaHealthService;
import com.cubs.core.ui.AppInfo;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * M0 dashboard: the visible end-to-end proof that JavaFX, Spring, Hibernate and Firebird are
 * connected. The role-aware dashboard required by the design replaces this at a later
 * milestone; until then it earns its place by making a broken database impossible to miss.
 */
@Component
public class DashboardController {

    @FXML private HBox statRow;
    @FXML private VBox healthBox;
    @FXML private VBox buildBox;

    private final SchemaHealthService healthService;

    public DashboardController(SchemaHealthService healthService) {
        this.healthService = healthService;
    }

    @FXML
    private void initialize() {
        SchemaHealth health = healthService.check();

        statRow.getChildren().clear();
        for (Map.Entry<String, Long> entry : health.counts().entrySet()) {
            statRow.getChildren().add(statCard(entry.getKey(), String.valueOf(entry.getValue())));
        }

        healthBox.getChildren().clear();
        if (!health.reachable()) {
            healthBox.getChildren().add(statusLine("Not reachable", health.detail(), "danger"));
            return;
        }

        healthBox.getChildren().add(statusLine(
                "Connected",
                "Firebird " + health.engineVersion(),
                health.schemaReady() ? "success" : "warning"));
        healthBox.getChildren().add(row("Schema tables", String.valueOf(health.tableCount())));
        healthBox.getChildren().add(row("Latest migration", health.latestMigration() == null ? "none" : health.latestMigration()));
        healthBox.getChildren().add(row("Migrations applied", String.valueOf(health.migrationCount())));
        healthBox.getChildren().add(row("Schema expected by this build", health.schemaReady() ? "present" : "incomplete"));

        buildBox.getChildren().clear();
        buildBox.getChildren().add(row("Application", AppInfo.displayVersion()));
        buildBox.getChildren().add(row("Java runtime", System.getProperty("java.version", "?")));
        buildBox.getChildren().add(row("JavaFX runtime", System.getProperty("javafx.runtime.version", "?")));
        buildBox.getChildren().add(row("Use cases implemented", "1 of 14 (CUBS_01)"));
    }

    private Region statCard(String label, String value) {
        Label caption = new Label(label);
        caption.getStyleClass().add("stat-label");

        Label figure = new Label(value);
        figure.getStyleClass().add("stat-value");

        VBox card = new VBox(4, figure, caption);
        card.getStyleClass().add("stat-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private Region row(String label, String value) {
        Label name = new Label(label);
        name.getStyleClass().add("kv-label");

        Label figure = new Label(value);
        figure.getStyleClass().add("kv-value");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox line = new HBox(8, name, spacer, figure);
        line.getStyleClass().add("kv-row");
        return line;
    }

    private Region statusLine(String status, String detail, String tone) {
        Label pill = new Label(status);
        pill.getStyleClass().addAll("badge", "badge-" + tone);

        Label text = new Label(detail == null ? "" : detail);
        text.getStyleClass().add("kv-label");
        text.setWrapText(true);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox line = new HBox(8, pill, text, spacer);
        line.getStyleClass().add("status-row");
        line.setMinHeight(Region.USE_PREF_SIZE);
        return line;
    }
}
