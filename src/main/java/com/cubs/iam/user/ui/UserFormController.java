package com.cubs.iam.user.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.SceneRouter;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.user.UserForm;
import com.cubs.iam.user.UserService;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

/** CUBS_07 Manage User, as a dedicated page. */
@Component
public class UserFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private Label passwordLabel;
    @FXML private TextField fullNameField;
    @FXML private TextField usernameField;
    @FXML private TextField emailField;
    @FXML private TextField contactField;
    @FXML private ComboBox<Role> roleField;
    @FXML private PasswordField passwordField;
    @FXML private Button saveButton;

    private final UserService userService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    private AppUser editing;

    public UserFormController(UserService userService, SessionContext session,
                              SceneRouter router, Errors errors) {
        this.userService = userService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        roleField.setItems(FXCollections.observableArrayList(Role.values()));
        roleField.setConverter(EnumLabels.of(Role::label));
    }

    /** Keeps the shell header in step with the record on screen. */
    private void refreshHeader() {
        String title = titleLabel == null ? "" : titleLabel.getText();
        String detail = subtitleLabel == null ? "" : subtitleLabel.getText();
        router.updateHeader(title, detail);
    }
    public void startNew() {
        editing = null;
        titleLabel.setText("New user");
        subtitleLabel.setText("An account for a member of staff. They choose their own password at first sign-in.");
        fullNameField.clear();
        usernameField.clear();
        usernameField.setDisable(false);
        emailField.clear();
        contactField.clear();
        roleField.setValue(Role.USER);
        passwordField.clear();
        passwordField.setDisable(false);
        passwordLabel.setText("Temporary password  *");
        metaLabel.setText("");
        hideAlert();
        saveButton.setDisable(!session.canAdd(ModuleCode.USER_MANAGEMENT));
        refreshHeader();
        fullNameField.requestFocus();
    }

    public void startEdit(AppUser user) {
        editing = user;
        titleLabel.setText("User: " + user.getUsername());
        subtitleLabel.setText("The temporary password of a forgotten one is issued from the list, not here.");
        fullNameField.setText(user.getFullName());
        usernameField.setText(user.getUsername());
        usernameField.setDisable(true);
        emailField.setText(user.getEmail());
        contactField.setText(user.getContactNumber());
        roleField.setValue(user.getRole());
        passwordField.clear();
        passwordField.setDisable(true);
        passwordLabel.setText("Temporary password");
        metaLabel.setText("Status " + user.getStatus().label()
                + "  ·  signed in " + (user.getLastLoginAt() == null
                        ? "never" : com.cubs.core.ui.Formats.dateTime(user.getLastLoginAt())));
        hideAlert();
        saveButton.setDisable(!session.canEdit(ModuleCode.USER_MANAGEMENT));
        refreshHeader();
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            UserForm form = new UserForm(
                    fullNameField.getText(),
                    usernameField.getText(),
                    emailField.getText(),
                    contactField.getText(),
                    roleField.getValue(),
                    passwordField.getText());

            if (editing == null) {
                AppUser created = userService.create(form);
                Dialogs.info(owner(), "Account created",
                        "The account '" + created.getUsername() + "' has been created. "
                                + "The holder must choose a new password at first sign-in.");
            } else {
                userService.update(editing.getUserId(), form);
            }
            onBack();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onBack() {
        router.showModule(ModuleCode.USER_MANAGEMENT);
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

    private javafx.stage.Window owner() {
        return titleLabel.getScene() == null ? null : titleLabel.getScene().getWindow();
    }
}
