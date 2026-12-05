package com.cubs.iam.auth.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.SceneRouter;
import com.cubs.iam.auth.FirstRunService;
import com.cubs.iam.domain.AppUser;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/**
 * The first-run screen: creates the first administrator on an empty database.
 *
 * <p>Shown instead of sign-in while the system has no accounts, which is what removes the need
 * for a published default password.</p>
 */
@Component
public class FirstRunController {

    @FXML private Label alertLabel;
    @FXML private TextField fullNameField;
    @FXML private TextField usernameField;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmField;
    @FXML private Button createButton;

    private final FirstRunService firstRunService;
    private final SceneRouter router;
    private final Errors errors;

    public FirstRunController(FirstRunService firstRunService, SceneRouter router, Errors errors) {
        this.firstRunService = firstRunService;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        Platform.runLater(fullNameField::requestFocus);
    }

    @FXML
    private void onCreate() {
        hideAlert();
        createButton.setDisable(true);

        try {
            AppUser admin = firstRunService.createAdministrator(new FirstRunService.Form(
                    fullNameField.getText(),
                    usernameField.getText(),
                    emailField.getText(),
                    passwordField.getText(),
                    confirmField.getText()));

            Dialogs.info(createButton.getScene() == null ? null : createButton.getScene().getWindow(),
                    "Administrator created",
                    "Sign in as '" + admin.getUsername() + "' with the password you just chose.");
            router.showLogin();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
            passwordField.clear();
            confirmField.clear();
            passwordField.requestFocus();
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        } finally {
            createButton.setDisable(false);
        }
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
}
