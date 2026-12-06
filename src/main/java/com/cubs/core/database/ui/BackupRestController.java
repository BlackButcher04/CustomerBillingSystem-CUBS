package com.cubs.core.database.ui;

import com.cubs.core.database.DatabaseBackupService;
import com.cubs.core.database.PendingRestore;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.ModalController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.Optional;

/**
 * Backup and restore, shown before sign-in.
 *
 * <p>Restore stages the restored database and restarts the application; the swap happens at the
 * next start by {@link PendingRestore}. A typed confirmation is required because this page is in
 * front of the login and a restore destroys the current data.</p>
 */
@Component
public class BackupRestController implements ModalController {

    /** What the operator must type. Not a word that can be produced by accident. */
    private static final String CONFIRMATION = "RESTORE";

    @FXML private Label ledeLabel;
    @FXML private Label alertLabel;
    @FXML private Label databaseLabel;
    @FXML private Label toolLabel;
    @FXML private Button backupButton;
    @FXML private Button restoreButton;

    private final DatabaseBackupService backupService;

    private Stage stage;

    public BackupRestController(DatabaseBackupService backupService) {
        this.backupService = backupService;
    }

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    @FXML
    private void initialize() {
        ledeLabel.setText("Copy the whole database to a file, or replace it from a file. "
                + "Backups are logical dumps taken with gbak, the tool that ships with Firebird.");

        databaseLabel.setText("Database file: " + backupService.databaseFile());
        toolLabel.setText(backupService.availabilityMessage());

        boolean available = backupService.available();
        backupButton.setDisable(!available);
        restoreButton.setDisable(!available);

        if (PendingRestore.exists()) {
            showAlert("A restore is already waiting to be applied. Restart the system to finish it.");
        }
    }

    // ------------------------------------------------------------------ actions

    @FXML
    private void onBackup() {
        hideAlert();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save a database backup");
        chooser.setInitialFileName(suggestedBackupName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Firebird backup", "*.fbk"));
        File target = chooser.showSaveDialog(owner());
        if (target == null) {
            return;
        }

        try {
            backupButton.setDisable(true);
            backupService.backup(target.toPath());
            Dialogs.info(owner(), "Backup complete",
                    "The database was copied to\n" + target.getAbsolutePath()
                            + "\n\nKeep the file somewhere other than this computer.");
        } catch (IOException failure) {
            showAlert("The backup failed: " + failure.getMessage());
        } finally {
            backupButton.setDisable(!backupService.available());
        }
    }

    @FXML
    private void onRestore() {
        hideAlert();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose a backup to restore");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Firebird backup", "*.fbk"));
        File source = chooser.showOpenDialog(owner());
        if (source == null) {
            return;
        }

        if (!confirmTyped()) {
            showAlert("Nothing was restored: the confirmation word was not entered.");
            return;
        }

        try {
            restoreButton.setDisable(true);
            backupService.stageRestore(source.toPath());

            Dialogs.info(owner(), "Restore prepared",
                    "The backup has been restored and is waiting to be applied.\n\n"
                            + "The current database will be kept as a .before-restore copy.\n"
                            + "The system must now close; start it again to finish.");

            close();
            javafx.application.Platform.exit();
        } catch (IOException failure) {
            showAlert("The restore failed: " + failure.getMessage());
            restoreButton.setDisable(!backupService.available());
        }
    }

    @FXML
    private void onClose() {
        close();
    }

    // ------------------------------------------------------------------ helpers

    /** Requires the operator to type the word, which a stray click cannot do. */
    private boolean confirmTyped() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(owner());
        dialog.setTitle("Confirm restore");
        dialog.setHeaderText("Restoring replaces the entire database.");
        dialog.setContentText("Type " + CONFIRMATION + " to continue:");

        Optional<String> typed = dialog.showAndWait();
        return typed.isPresent() && CONFIRMATION.equals(typed.get().trim().toUpperCase());
    }

    private String suggestedBackupName() {
        String name = backupService.databaseFile().getFileName().toString();
        String stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return base + "-" + stamp + ".fbk";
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

    private Window owner() {
        return ledeLabel.getScene() == null ? null : ledeLabel.getScene().getWindow();
    }
}
