package com.cubs.iam.auth.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.SceneRouter;
import com.cubs.iam.auth.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import org.springframework.stereotype.Component;

/**
 * CUBS_01 A-1: sets a new password over the temporary one before the dashboard opens.
 */
@Component
public class ChangePasswordController {

    @FXML private PasswordField newPasswordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Label alertLabel;
    @FXML private Label whoLabel;
    @FXML private Label hintLabel;
    @FXML private Button saveButton;

    private final AuthService authService;
    private final SceneRouter router;
    private final Errors errors;
    private final SessionContext session;

    public ChangePasswordController(AuthService authService, SceneRouter router,
                                    Errors errors, SessionContext session) {
        this.authService = authService;
        this.router = router;
        this.errors = errors;
        this.session = session;
    }

    @FXML
    private void initialize() {
        session.current().ifPresent(user ->
                whoLabel.setText("Signed in as " + user.fullName() + " (" + user.username() + ")"));
        Platform.runLater(newPasswordField::requestFocus);
    }

    @FXML
    private void onSave() {
        hideAlert();
        saveButton.setDisable(true);

        try {
            authService.changePassword(newPasswordField.getText(), confirmPasswordField.getText());
            hintLabel.setText("Your password has been changed.");
            router.showShell();
        } catch (CubsException failure) {
            showError(errors.describe(failure));
            newPasswordField.clear();
            confirmPasswordField.clear();
            newPasswordField.requestFocus();
        } catch (RuntimeException unexpected) {
            showError(errors.text("error.unexpected"));
        } finally {
            saveButton.setDisable(false);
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
