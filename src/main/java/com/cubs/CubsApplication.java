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

        String[] rawArgs = getParameters().getRaw().toArray(String[]::new);
        context = new SpringApplicationBuilder(CubsSpringBootApp.class)
                .web(WebApplicationType.NONE)
                .headless(false)
                .run(rawArgs);
    }

    @Override
    public void start(Stage primaryStage) {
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
