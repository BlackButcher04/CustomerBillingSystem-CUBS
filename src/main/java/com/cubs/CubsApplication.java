package com.cubs;

import com.cubs.core.database.PendingRestore;
import com.cubs.core.ui.AppInfo;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.SceneRouter;
import javafx.application.Application;
import javafx.stage.Stage;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * JavaFX application that owns the Spring context.
 *
 * <p>Lifecycle: Spring is built in {@link #init()} (which runs off the JavaFX thread), the
 * window is created in {@link #start(Stage)} on the JavaFX thread, and the context is closed
 * on {@link #stop()} so Hikari and Hibernate shut down cleanly instead of leaving the
 * Firebird attachment open.</p>
 */
public class CubsApplication extends Application {

    private ConfigurableApplicationContext context;
    private boolean closing;
    private Throwable startupFailure;
    private String databaseNote;

    static void launchApp(String[] args) {
        Application.launch(CubsApplication.class, args);
    }

    @Override
    public void init() {
        // A staged restore is swapped in here, before Spring opens any connection: Firebird keeps
        // the database file open while an attachment exists, so this is the only moment the file
        // can be replaced.
        String restoreOutcome = PendingRestore.applyIfPending();
        if (restoreOutcome != null) {
            System.out.println("[CUBS] " + restoreOutcome);
        }

        // A customer PC needs Firebird installed and nothing else: an empty database is created here,
        // before Spring connects, and Flyway migrates it on the same start.
        databaseNote = com.cubs.core.database.DatabaseBootstrap.ensureDatabase();
        if (databaseNote != null) {
            System.out.println("[CUBS] " + databaseNote);
        }

        String[] rawArgs = getParameters().getRaw().toArray(String[]::new);
        try {
            context = new SpringApplicationBuilder(CubsSpringBootApp.class)
                    .web(WebApplicationType.NONE)
                    .headless(false)
                    .run(rawArgs);
        } catch (Throwable failure) {
            // An unreachable database is an ordinary condition on a new machine, not a crash.
            // Letting this escape made the jpackage launcher show "Failed to launch JVM", which
            // says nothing about the actual problem.
            startupFailure = failure;
            System.err.println("[CUBS] startup failed: " + describe(failure));
        }
    }

    @Override
    public void start(Stage primaryStage) {
        if (startupFailure != null) {
            showStartupFailure(primaryStage, startupFailure);
            return;
        }
        SceneRouter router = context.getBean(SceneRouter.class);
        // A database with no accounts opens on first-run setup instead of sign-in.
        router.start(primaryStage, context.getBean(com.cubs.iam.auth.FirstRunService.class).isSetupRequired());
        primaryStage.show();

        primaryStage.setOnCloseRequest(event -> {
            if (closing) {
                return;
            }
            event.consume();
            askOnClose(primaryStage);
        });
    }

    /** What the operator sees instead of a stack trace: what failed, where, and what to do. */
    private void showStartupFailure(Stage stage, Throwable failure) {
        String database = System.getenv().getOrDefault("CUBS_DB_FILE", "C:/Data/CUBS/CUBS.FDB");
        String host = System.getenv().getOrDefault("CUBS_DB_HOST", "localhost");
        String detail = describe(failure);

        javafx.scene.control.Label heading = new javafx.scene.control.Label(
                "CUBS cannot reach its database");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #111827;");

        javafx.scene.control.Label where = new javafx.scene.control.Label(
                "Database: " + database + "\nServer: " + host + ":"
                        + System.getenv().getOrDefault("CUBS_DB_PORT", "3050"));
        where.setStyle("-fx-font-family: Consolas, monospace; -fx-text-fill: #374151;");

        final String fullDetail = databaseNote == null ? detail : detail + "\n\n" + databaseNote;
        javafx.scene.control.Label why = new javafx.scene.control.Label(fullDetail);
        why.setWrapText(true);
        why.setMaxWidth(Double.MAX_VALUE);
        why.setStyle("-fx-text-fill: #B91C1C;");

        javafx.scene.control.Label intro = new javafx.scene.control.Label("Three ways forward:");
        intro.setStyle("-fx-text-fill: #374151;");

        javafx.scene.layout.VBox steps = new javafx.scene.layout.VBox(6);
        String[] lines = {
            "1.  Install Firebird 5 on this computer, create the database file, then open CUBS again.",
            "2.  Database on another machine? Start CUBS with CUBS_DB_HOST and CUBS_DB_FILE set.",
            "3.  Restoring a backup? Place the .fbk in place and restart."};
        for (String line : lines) {
            javafx.scene.control.Label step = new javafx.scene.control.Label(line);
            step.setWrapText(true);
            step.setMaxWidth(Double.MAX_VALUE);
            step.setStyle("-fx-text-fill: #374151;");
            steps.getChildren().add(step);
        }
        javafx.scene.control.Button copy = new javafx.scene.control.Button("Copy details");
        copy.setOnAction(event -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString("CUBS " + AppInfo.displayVersion() + "\nDatabase: " + database
                    + "\nServer: " + host + "\n\n" + fullDetail);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        javafx.scene.control.Button close = new javafx.scene.control.Button("Close");
        close.setDefaultButton(true);
        close.setOnAction(event -> {
            stage.close();
            javafx.application.Platform.exit();
        });

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(10, copy, close);
        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(14, heading, where, why, intro, steps, buttons);
        root.setPadding(new javafx.geometry.Insets(28));
        root.setStyle("-fx-background-color: #FFFFFF;");
        // the window is wider than the text: let every label wrap inside it
        heading.setWrapText(true);
        where.setWrapText(false);
        where.setMaxWidth(Double.MAX_VALUE);
        root.setFillWidth(true);

        javafx.scene.control.ScrollPane scroller = new javafx.scene.control.ScrollPane(root);
        scroller.setFitToWidth(true);
        // nothing may be wider than the window: every label wraps to the viewport
        root.prefWidthProperty().bind(scroller.widthProperty().subtract(4));
        scroller.setStyle("-fx-background-color: #FFFFFF; -fx-background: #FFFFFF;");

        javafx.scene.Scene scene = new javafx.scene.Scene(scroller, 860, 560);
        stage.setTitle(AppInfo.NAME + " - database not reachable");
        stage.setScene(scene);
        stage.show();
    }

    /** The innermost message, which is the one that names the file or the refusal. */
    private static String describe(Throwable failure) {
        Throwable cause = failure;
        String message = null;
        while (cause != null) {
            if (cause.getMessage() != null && !cause.getMessage().isBlank()) {
                message = cause.getMessage();
            }
            cause = cause.getCause();
        }
        if (message == null) {
            message = failure.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        return message.length() > 500 ? message.substring(0, 500) + "..." : message;
    }
    /** Closing asks first, the way a trade package does: back up, leave, or stay. */
    private void askOnClose(Stage stage) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        alert.initOwner(stage);
        alert.setTitle("Closing " + AppInfo.NAME);
        alert.setHeaderText("Closing " + AppInfo.NAME);
        alert.setContentText("Please remember to back up your valuable data regularly."
                + "\nChoose your next action");
        javafx.scene.control.ButtonType close = new javafx.scene.control.ButtonType(
                "Close", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        javafx.scene.control.ButtonType backup = new javafx.scene.control.ButtonType(
                "Backup...", javafx.scene.control.ButtonBar.ButtonData.OTHER);
        javafx.scene.control.ButtonType cancel = new javafx.scene.control.ButtonType(
                "Cancel", javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(close, backup, cancel);

        java.util.Optional<javafx.scene.control.ButtonType> choice = alert.showAndWait();
        if (choice.isEmpty() || choice.get() == cancel) {
            return;
        }
        if (choice.get() == backup) {
            // the window stays open: after a backup the operator still decides when to leave
            runBackup(stage);
            return;
        }
        closing = true;
        stage.close();
        javafx.application.Platform.exit();
    }

    /** Backup straight from the closing prompt, so the advice above is actionable. */
    private void runBackup(Stage stage) {
        com.cubs.core.database.DatabaseBackupService service =
                context.getBean(com.cubs.core.database.DatabaseBackupService.class);
        if (!service.available()) {
            Dialogs.warning(stage, "Backup", service.availabilityMessage());
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Save a backup of the database");
        chooser.setInitialFileName("CUBS-" + java.time.LocalDate.now() + ".fbk");
        chooser.getExtensionFilters().add(
                new javafx.stage.FileChooser.ExtensionFilter("Firebird backup", "*.fbk"));
        java.io.File target = chooser.showSaveDialog(stage);
        if (target == null) {
            return;
        }
        try {
            java.nio.file.Path written = service.backup(target.toPath());
            Dialogs.info(stage, "Backup", "The backup was written to\n" + written.toAbsolutePath());
        } catch (java.io.IOException failure) {
            Dialogs.error(stage, "Backup", "The backup could not be written: " + failure.getMessage());
        }
    }

    @Override
    public void stop() {
        if (context != null) {
            context.close();
        }
    }
}
