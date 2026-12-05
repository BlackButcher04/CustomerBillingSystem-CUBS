package com.cubs.ui;

import com.cubs.domain.security.AppUser;
import com.cubs.security.AuthException;
import com.cubs.security.AuthService;
import com.cubs.security.SessionContext;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import org.springframework.stereotype.Component;

@Component
public class ChangePasswordController {

    private final AuthService authService;
    private final SessionContext session;
    private final SceneRouter router;

    @FXML
    private PasswordField newPasswordField;

    @FXML
    private PasswordField confirmPasswordField;

    @FXML
    private Label messageLabel;

    @FXML
    private Label userLabel;

    @FXML
    private Button saveButton;

    public ChangePasswordController(AuthService authService, SessionContext session, SceneRouter router) {
        this.authService = authService;
        this.session = session;
        this.router = router;
    }

    @FXML
    public void initialize() {
        AppUser user = session.getUser();
        if (user == null) {
            Platform.runLater(router::showLogin);
            return;
        }
        userLabel.setText("Signed in as " + user.getUsername() + " · " + user.getRole());
        hideMessage();
        Platform.runLater(newPasswordField::requestFocus);
    }

    @FXML
    private void onSave() {
        hideMessage();
        saveButton.setDisable(true);
        try {
            authService.changePassword(newPasswordField.getText(), confirmPasswordField.getText());
            router.showShell();
        } catch (AuthException ex) {
            showMessage(ex.getMessage());
            saveButton.setDisable(false);
            newPasswordField.requestFocus();
        } catch (Exception ex) {
            showMessage("Unable to change the password right now. Please try again.");
            saveButton.setDisable(false);
        }
    }

    @FXML
    private void onSignOut() {
        authService.logout();
        router.showLogin();
    }

    private void showMessage(String text) {
        messageLabel.setText(text);
        messageLabel.setVisible(true);
        messageLabel.setManaged(true);
    }

    private void hideMessage() {
        messageLabel.setText("");
        messageLabel.setVisible(false);
        messageLabel.setManaged(false);
    }
}
