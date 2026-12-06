package com.cubs.iam.auth.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.ui.Modals;
import com.cubs.core.ui.SceneRouter;
import com.cubs.iam.auth.AuthService;
import com.cubs.iam.auth.LoginResult;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/**
 * CUBS_01 Login screen.
 *
 * <p>Whatever the authentication service rejects, the screen shows the specification's own
 * wording and leaves the password field empty and focused, so a retry is one keystroke away.
 * A4 of the flow — a successful sign-in either opens the dashboard or, when the account holds a
 * temporary password, the set-a-new-password screen first.</p>
 */
@Component
public class LoginController {

    private static final String FORGOT_PASSWORD_MESSAGE =
            "The password must be replaced by the ADMIN. Please contact the administrator, who will "
                    + "set a temporary password through Manage User and send it to your registered e-mail address.";

    /** Backup and restore sit in front of sign-in, as the owner decided. */
    @FXML
    private void onBackupRestore() {
        modals.open(usernameField.getScene() == null ? null : usernameField.getScene().getWindow(),
                "/fxml/backup-restore.fxml", "Backup and restore", controller -> {
                });
    }
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label alertLabel;
    @FXML private Label hintLabel;
    @FXML private Button loginButton;

    private final AuthService authService;
    private final SceneRouter router;
    private final Modals modals;
    private final Errors errors;

    public LoginController(AuthService authService, SceneRouter router, Modals modals, Errors errors) {
        this.authService = authService;
        this.modals = modals;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        Platform.runLater(usernameField::requestFocus);
    }

    @FXML
    private void onLogin() {
        hideAlert();
        loginButton.setDisable(true);
        try {
            LoginResult result = authService.login(usernameField.getText(), passwordField.getText());

            // A-1 consequence: a temporary password must be replaced before the dashboard.
            if (result.mustChangePassword()) {
                router.showChangePassword();
            } else {
                router.showShell();
            }
        } catch (CubsException failure) {
            showError(errors.describe(failure));
            passwordField.clear();
            passwordField.requestFocus();
        } catch (RuntimeException unexpected) {
            showError(errors.text("error.unexpected"));
        } finally {
            loginButton.setDisable(false);
        }
    }

    @FXML
    private void onForgotPassword() {
        hintLabel.setText(FORGOT_PASSWORD_MESSAGE);
        hintLabel.getStyleClass().remove("hint-warning");
        if (!hintLabel.getStyleClass().contains("hint-warning")) {
            hintLabel.getStyleClass().add("hint-warning");
        }
    }

    private void showError(String message) {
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
