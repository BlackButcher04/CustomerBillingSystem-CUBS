package com.cubs.iam.user.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Formats;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.user.UserForm;
import com.cubs.iam.user.UserService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * CUBS_07 Manage User.
 *
 * <p>Master and detail on one screen: selecting a row loads the account form, and "Add user"
 * clears it. Validation failures show the specification's wording inline rather than in a
 * dialog, so the offending form stays visible while it is corrected.</p>
 */
@Component
public class UserListController {

    private static final String ALL_ROLES = "All roles";
    private static final String ALL_STATUSES = "All statuses";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> roleFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<AppUser> table;
    @FXML private TableColumn<AppUser, String> colUsername;
    @FXML private TableColumn<AppUser, String> colFullName;
    @FXML private TableColumn<AppUser, String> colEmail;
    @FXML private TableColumn<AppUser, String> colRole;
    @FXML private TableColumn<AppUser, String> colStatus;
    @FXML private TableColumn<AppUser, String> colLastLogin;

    @FXML private Button addButton;
    @FXML private Button editButton;
    @FXML private Button resetButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private Label metaLabel;
    @FXML private TextField fullNameField;
    @FXML private TextField usernameField;
    @FXML private TextField emailField;
    @FXML private TextField contactField;
    @FXML private ComboBox<Role> roleField;
    @FXML private Label passwordLabel;
    @FXML private PasswordField passwordField;
    @FXML private Button saveButton;

    private final UserService userService;
    private final SessionContext session;
    private final Errors errors;

    /** The row being edited, or null when the form is creating a new account. */
    private AppUser editing;

    public UserListController(UserService userService, SessionContext session, Errors errors) {
        this.userService = userService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        bindColumns();
        bindFilters();

        roleField.setItems(FXCollections.observableArrayList(Role.values()));
        roleField.setConverter(EnumLabels.of(Role::label));

        table.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    if (selected != null) {
                        loadIntoForm(selected);
                    }
                    updateActionState();
                });

        addButton.setDisable(!session.canAdd(ModuleCode.USER_MANAGEMENT));
        clearForm();
        refresh();
    }

    // ------------------------------------------------------------------ list

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        List<AppUser> found = userService.search(
                searchField.getText(),
                selectedRole(),
                selectedStatus());

        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " account" : " accounts"));
        updateActionState();
    }

    private Role selectedRole() {
        String chosen = roleFilter.getValue();
        if (chosen == null || ALL_ROLES.equals(chosen)) {
            return null;
        }
        return Role.valueOf(chosen);
    }

    private UserStatus selectedStatus() {
        String chosen = statusFilter.getValue();
        if (chosen == null || ALL_STATUSES.equals(chosen)) {
            return null;
        }
        return UserStatus.valueOf(chosen);
    }

    private void bindFilters() {
        roleFilter.setItems(FXCollections.observableArrayList(
                ALL_ROLES, Role.USER.name(), Role.ADMIN.name()));
        roleFilter.setValue(ALL_ROLES);

        statusFilter.setItems(FXCollections.observableArrayList(
                ALL_STATUSES, UserStatus.ACTIVE.name(), UserStatus.INACTIVE.name()));
        statusFilter.setValue(ALL_STATUSES);

        roleFilter.valueProperty().addListener((observable, previous, next) -> refresh());
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());
    }

    private void bindColumns() {
        colUsername.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUsername()));
        colFullName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getFullName()));
        colEmail.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getEmail()));
        colRole.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRole().label()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));
        colLastLogin.setCellValueFactory(cell -> new SimpleStringProperty(
                Formats.dateTime(cell.getValue().getLastLoginAt())));
    }

    // ------------------------------------------------------------------ form

    @FXML
    private void onAdd() {
        table.getSelectionModel().clearSelection();
        clearForm();
        fullNameField.requestFocus();
    }

    @FXML
    private void onEdit() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            loadIntoForm(selected);
            fullNameField.requestFocus();
        }
    }

    @FXML
    private void onCancel() {
        table.getSelectionModel().clearSelection();
        clearForm();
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

            clearForm();
            refresh();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    // ------------------------------------------------------------------ row actions

    @FXML
    private void onReset() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Reset password",
                "Generate a temporary password for '" + selected.getUsername() + "'?\n\n"
                        + "The holder must choose a new password at the next sign-in.")) {
            return;
        }
        try {
            String temporary = userService.resetPassword(selected.getUserId());
            Dialogs.info(owner(), "Temporary password",
                    "The temporary password for '" + selected.getUsername() + "' is:\n\n"
                            + temporary
                            + "\n\nPass it on securely. It must be changed at the next sign-in.");
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Reset password", errors.describe(failure));
        }
    }

    @FXML
    private void onDeactivate() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Deactivate account",
                "Deactivate '" + selected.getUsername() + "'?\n\n"
                        + "The account is kept for the documents and audit records that refer to it, "
                        + "but it can no longer sign in.")) {
            return;
        }
        try {
            userService.deactivate(selected.getUserId());
            table.getSelectionModel().clearSelection();
            clearForm();
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate account", errors.describe(failure));
        }
    }

    // ------------------------------------------------------------------ state

    private void loadIntoForm(AppUser user) {
        editing = user;
        formTitle.setText("Account: " + user.getUsername());
        fullNameField.setText(user.getFullName());
        usernameField.setText(user.getUsername());
        emailField.setText(user.getEmail());
        contactField.setText(user.getContactNumber());
        roleField.setValue(user.getRole());

        passwordLabel.setVisible(false);
        passwordLabel.setManaged(false);
        passwordField.setVisible(false);
        passwordField.setManaged(false);

        metaLabel.setText("Status " + user.getStatus().label()
                + " · failed sign-ins " + user.getFailedLoginCount()
                + (user.getLockedUntil() == null ? "" : " · locked until " + Formats.dateTime(user.getLockedUntil())));
        hideAlert();
        updateActionState();
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("New account");
        fullNameField.clear();
        usernameField.clear();
        emailField.clear();
        contactField.clear();
        roleField.setValue(Role.USER);

        passwordLabel.setVisible(true);
        passwordLabel.setManaged(true);
        passwordField.setVisible(true);
        passwordField.setManaged(true);
        passwordField.clear();

        metaLabel.setText("The holder must choose a new password at the first sign-in.");
        hideAlert();
        updateActionState();
    }

    private void updateActionState() {
        boolean hasSelection = table.getSelectionModel().getSelectedItem() != null;
        boolean mayEdit = session.canEdit(ModuleCode.USER_MANAGEMENT);
        boolean mayReset = session.canEdit(ModuleCode.USER_MANAGEMENT);

        editButton.setDisable(!hasSelection || !mayEdit);
        resetButton.setDisable(!hasSelection || !mayReset);
        deactivateButton.setDisable(!hasSelection || !mayEdit);
        saveButton.setDisable(editing == null
                ? !session.canAdd(ModuleCode.USER_MANAGEMENT)
                : !session.canEdit(ModuleCode.USER_MANAGEMENT));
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

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
