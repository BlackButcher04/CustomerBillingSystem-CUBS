package com.cubs.iam.user.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.ui.Formats;
import com.cubs.core.ui.SceneRouter;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.user.UserService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.util.List;

/** CUBS_07 Manage User: the list page. */
@Component
public class UserListController {

    private static final String ANY = "Any";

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
    @FXML private Button openButton;
    @FXML private Button resetButton;
    @FXML private Button deactivateButton;
    @FXML private Label countLabel;

    private final UserService userService;
    private final SessionContext session;
    private final SceneRouter router;
    private final Errors errors;

    public UserListController(UserService userService, SessionContext session,
                              SceneRouter router, Errors errors) {
        this.userService = userService;
        this.session = session;
        this.router = router;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        colUsername.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUsername()));
        colFullName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getFullName()));
        colEmail.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getEmail() == null ? "" : cell.getValue().getEmail()));
        colRole.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRole().label()));
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus().label()));
        colLastLogin.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getLastLoginAt() == null ? "never" : Formats.dateTime(cell.getValue().getLastLoginAt())));

        roleFilter.setItems(FXCollections.observableArrayList(
                ANY, Role.USER.name(), Role.ADMIN.name()));
        roleFilter.setValue(ANY);
        roleFilter.setConverter(EnumLabels.forName(name -> ANY.equals(name) ? ANY : Role.valueOf(name).label()));
        roleFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        statusFilter.setItems(FXCollections.observableArrayList(
                ANY, UserStatus.ACTIVE.name(), UserStatus.INACTIVE.name()));
        statusFilter.setValue(ANY);
        statusFilter.setConverter(EnumLabels.forName(
                name -> ANY.equals(name) ? ANY : UserStatus.valueOf(name).label()));
        statusFilter.valueProperty().addListener((observable, previous, next) -> refresh());

        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, next) -> updateActions());
        table.setRowFactory(view -> {
            var row = new javafx.scene.control.TableRow<AppUser>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    onOpen();
                }
            });
            return row;
        });

        addButton.setDisable(!session.canAdd(ModuleCode.USER_MANAGEMENT));
        refresh();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    private void refresh() {
        Role role = ANY.equals(roleFilter.getValue()) || roleFilter.getValue() == null
                ? null : Role.valueOf(roleFilter.getValue());
        UserStatus status = ANY.equals(statusFilter.getValue()) || statusFilter.getValue() == null
                ? null : UserStatus.valueOf(statusFilter.getValue());

        List<AppUser> found = userService.search(searchField.getText(), role, status);
        table.setItems(FXCollections.observableArrayList(found));
        countLabel.setText(found.size() + (found.size() == 1 ? " user" : " users"));
        updateActions();
    }

    @FXML
    private void onNew() {
        UserFormController form = router.showView("/fxml/user-form.fxml",
                "New user", "Create an account");
        form.startNew();
    }

    @FXML
    private void onOpen() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        UserFormController form = router.showView("/fxml/user-form.fxml",
                "User " + selected.getUsername(), selected.getFullName());
        form.startEdit(selected);
    }

    @FXML
    private void onResetPassword() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Reset password",
                "Issue a new temporary password for '" + selected.getUsername() + "'?\n\n"
                        + "The holder must choose a new password the next time they sign in.")) {
            return;
        }
        try {
            String temporary = userService.resetPassword(selected.getUserId());
            Dialogs.info(owner(), "Temporary password",
                    "A temporary password has been issued for '" + selected.getUsername() + "'.\n\n"
                            + temporary + "\n\n"
                            + "It is also written to the log, because no mail server is configured.");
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
        if (!Dialogs.confirm(owner(), "Deactivate user",
                "Deactivate '" + selected.getUsername() + "'?\n\n"
                        + "The account stops signing in, but its documents and audit records keep pointing at it.")) {
            return;
        }
        try {
            userService.deactivate(selected.getUserId());
            refresh();
        } catch (CubsException failure) {
            Dialogs.error(owner(), "Deactivate user", errors.describe(failure));
        }
    }

    private void updateActions() {
        AppUser selected = table.getSelectionModel().getSelectedItem();
        boolean hasSelection = selected != null;
        openButton.setDisable(!hasSelection);
        resetButton.setDisable(!hasSelection || !session.canEdit(ModuleCode.USER_MANAGEMENT));
        // An account cannot deactivate itself out of existence.
        deactivateButton.setDisable(!hasSelection
                || !session.canEdit(ModuleCode.USER_MANAGEMENT)
                || selected.getUserId().equals(session.current().map(user -> user.userId()).orElse(null)));
    }

    private Window owner() {
        return table.getScene() == null ? null : table.getScene().getWindow();
    }
}
