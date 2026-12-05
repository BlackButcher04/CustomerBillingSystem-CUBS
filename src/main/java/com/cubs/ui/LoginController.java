package com.cubs.ui;

import com.cubs.domain.security.AppUser;
import com.cubs.security.AuthException;
import com.cubs.security.AuthService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.prefs.Preferences;

@Component
public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);
    private static final Preferences PREFS = Preferences.userNodeForPackage(LoginController.class);
    private static final String REMEMBERED_USERNAME = "rememberedUsername";

    private final AuthService authService;
    private final SceneRouter router;

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private CheckBox keepSignedIn;

    @FXML
    private Label messageLabel;

    @FXML
    private Button loginButton;

    public LoginController(AuthService authService, SceneRouter router) {
        this.authService = authService;
        this.router = router;
    }

    @FXML
    public void initialize() {
        hideMessage();

        String remembered = PREFS.get(REMEMBERED_USERNAME, "");
        if (!remembered.isBlank()) {
            usernameField.setText(remembered);
            keepSignedIn.setSelected(true);
        }

        usernameField.setOnAction(event -> passwordField.requestFocus());
        Platform.runLater(() -> {
            if (usernameField.getText() == null || usernameField.getText().isBlank()) {
                usernameField.requestFocus();
            } else {
                passwordField.requestFocus();
            }
        });
    }

    @FXML
    private void onLogin() {
        hideMessage();
        loginButton.setDisable(true);

        String username = usernameField.getText();
        String password = passwordField.getText();

        Task<AppUser> task = new Task<>() {
            @Override
            protected AppUser call() {
                return authService.login(username, password);
            }
        };

        task.setOnSucceeded(event -> {
            loginButton.setDisable(false);
            AppUser user = task.getValue();

            if (keepSignedIn.isSelected()) {
                PREFS.put(REMEMBERED_USERNAME, user.getUsername());
            } else {
                PREFS.remove(REMEMBERED_USERNAME);
            }

            if (user.isMustChangePassword()) {
                router.showChangePassword();
            } else {
                router.showShell();
            }
        });

        task.setOnFailed(event -> {
            loginButton.setDisable(false);
            Throwable error = task.getException();
            if (error instanceof AuthException authException) {
                showMessage(authException.getMessage(), true);
            } else {
                log.error("Unexpected sign-in failure", error);
                showMessage("Unable to sign in right now. Please try again.", true);
            }
            passwordField.clear();
            passwordField.requestFocus();
        });

        Thread worker = new Thread(task, "cubs-login");
        worker.setDaemon(true);
        worker.start();
    }

    @FXML
    private void onForgotPassword() {
        showMessage("Contact the administrator to reset your password.", false);
    }

    private void showMessage(String text, boolean error) {
        messageLabel.setText(text);
        messageLabel.setVisible(true);
        messageLabel.setManaged(true);
        messageLabel.getStyleClass().removeAll("error-text", "info-text");
        messageLabel.getStyleClass().add(error ? "error-text" : "info-text");
    }

    private void hideMessage() {
        messageLabel.setText("");
        messageLabel.setVisible(false);
        messageLabel.setManaged(false);
    }
}
