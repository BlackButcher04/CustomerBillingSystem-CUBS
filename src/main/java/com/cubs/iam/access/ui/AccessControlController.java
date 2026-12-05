package com.cubs.iam.access.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.ui.EnumLabels;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.access.AccessControlService;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.user.UserService;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/**
 * CUBS_11 Manage User Access Control.
 *
 * <p>Two tabs over the same 13-module matrix: the rights a role gets by default, and the
 * overrides one user carries on top of their role. The per-user tab shows the role's rights
 * as a starting point, so the administrator sees what will apply if nothing is changed.</p>
 */
@Component
public class AccessControlController {

    private static final String[] RIGHT_LABELS = {"View", "Add", "Edit", "Delete"};

    @FXML private TabPane tabs;
    @FXML private ComboBox<Role> roleField;
    @FXML private GridPane roleGrid;
    @FXML private Label roleAlert;
    @FXML private ComboBox<AppUser> userField;
    @FXML private GridPane userGrid;
    @FXML private Label userAlert;
    @FXML private Label inheritHint;

    private final AccessControlService accessControl;
    private final UserService userService;
    private final SessionContext session;
    private final Errors errors;

    private final Map<ModuleCode, CheckBox[]> roleCells = new EnumMap<>(ModuleCode.class);
    private final Map<ModuleCode, CheckBox[]> userCells = new EnumMap<>(ModuleCode.class);

    public AccessControlController(AccessControlService accessControl, UserService userService,
                                   SessionContext session, Errors errors) {
        this.accessControl = accessControl;
        this.userService = userService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        buildMatrix(roleGrid, roleCells);
        buildMatrix(userGrid, userCells);

        roleField.setItems(FXCollections.observableArrayList(Role.values()));
        roleField.setConverter(EnumLabels.of(Role::label));
        roleField.setValue(Role.USER);
        roleField.valueProperty().addListener((observable, previous, next) -> loadRole());

        userField.setItems(FXCollections.observableArrayList(userService.all()));
        userField.valueProperty().addListener((observable, previous, next) -> loadUser());

        loadRole();

        if (!userField.getItems().isEmpty()) {
            userField.setValue(userField.getItems().get(0));
        }

        boolean editable = session.canEdit(ModuleCode.ACCESS_CONTROL) && session.isAdmin();
        roleGrid.setDisable(!editable);
        userGrid.setDisable(!editable);
    }

    // ------------------------------------------------------------------ role tab

    @FXML
    private void onSaveRole() {
        hide(roleAlert);
        try {
            accessControl.saveRole(roleField.getValue(), readMatrix(roleCells));
            loadRole();
        } catch (CubsException failure) {
            show(roleAlert, errors.describe(failure));
        }
    }

    private void loadRole() {
        Role role = roleField.getValue();
        if (role == null) {
            return;
        }
        writeMatrix(roleCells, accessControl.roleMatrix(role));
        hide(roleAlert);
    }

    // ------------------------------------------------------------------ user tab

    @FXML
    private void onSaveUser() {
        hide(userAlert);
        AppUser user = userField.getValue();
        if (user == null) {
            return;
        }
        try {
            accessControl.saveUserOverrides(user.getUserId(), readMatrix(userCells));
            loadUser();
        } catch (CubsException failure) {
            show(userAlert, errors.describe(failure));
        }
    }

    @FXML
    private void onResetUser() {
        hide(userAlert);
        AppUser user = userField.getValue();
        if (user == null) {
            return;
        }
        try {
            accessControl.resetUserOverrides(user.getUserId());
            loadUser();
        } catch (CubsException failure) {
            show(userAlert, errors.describe(failure));
        }
    }

    private void loadUser() {
        AppUser user = userField.getValue();
        if (user == null) {
            return;
        }

        Map<ModuleCode, AccessRight> overrides = accessControl.userOverrides(user.getUserId());
        Map<ModuleCode, AccessRight> roleRights = accessControl.roleMatrix(user.getRole());

        // Show what will actually apply: the override where one exists, otherwise the role.
        Map<ModuleCode, AccessRight> effective = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            effective.put(module, overrides.getOrDefault(module, roleRights.get(module)));
        }
        writeMatrix(userCells, effective);

        inheritHint.setText(overrides.isEmpty()
                ? "Inheriting every right from the role " + user.getRole().label()
                + ". Change any box to create an override."
                : overrides.size() + " module override(s) on top of the role " + user.getRole().label() + ".");
        hide(userAlert);
    }

    // ------------------------------------------------------------------ matrix

    private void buildMatrix(GridPane grid, Map<ModuleCode, CheckBox[]> cells) {
        grid.setHgap(18);
        grid.setVgap(6);
        grid.setPadding(new Insets(4, 4, 12, 4));

        ColumnConstraints first = new ColumnConstraints();
        first.setMinWidth(220);
        first.setPrefWidth(280);
        // Deliberately no horizontal grow: the right columns stay next to the module name
        // instead of being pushed to the far edge of the card.
        grid.getColumnConstraints().add(first);
        for (int i = 0; i < RIGHT_LABELS.length; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setMinWidth(70);
            column.setHalignment(javafx.geometry.HPos.CENTER);
            grid.getColumnConstraints().add(column);
        }

        grid.add(header("Module"), 0, 0);
        for (int i = 0; i < RIGHT_LABELS.length; i++) {
            grid.add(header(RIGHT_LABELS[i]), i + 1, 0);
        }

        int row = 1;
        for (ModuleCode module : ModuleCode.values()) {
            Label name = new Label(module.label());
            name.getStyleClass().add("matrix-row-label");
            grid.add(name, 0, row);

            CheckBox[] boxes = new CheckBox[RIGHT_LABELS.length];
            for (int i = 0; i < RIGHT_LABELS.length; i++) {
                CheckBox box = new CheckBox();
                box.setAlignment(Pos.CENTER);
                box.setMaxWidth(Double.MAX_VALUE);
                grid.add(box, i + 1, row);
                boxes[i] = box;
            }
            cells.put(module, boxes);
            row++;
        }
    }

    private Label header(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("matrix-header");
        return label;
    }

    private Map<ModuleCode, AccessRight> readMatrix(Map<ModuleCode, CheckBox[]> cells) {
        Map<ModuleCode, AccessRight> matrix = new EnumMap<>(ModuleCode.class);
        cells.forEach((module, boxes) -> matrix.put(module, AccessRight.of(
                boxes[0].isSelected(),
                boxes[1].isSelected(),
                boxes[2].isSelected(),
                boxes[3].isSelected())));
        return matrix;
    }

    private void writeMatrix(Map<ModuleCode, CheckBox[]> cells, Map<ModuleCode, AccessRight> matrix) {
        cells.forEach((module, boxes) -> {
            AccessRight right = matrix.getOrDefault(module, AccessRight.NONE);
            boxes[0].setSelected(right.canView());
            boxes[1].setSelected(right.canAdd());
            boxes[2].setSelected(right.canEdit());
            boxes[3].setSelected(right.canDelete());
        });
    }

    private void show(Label target, String message) {
        target.setText(message);
        target.setVisible(true);
        target.setManaged(true);
    }

    private void hide(Label target) {
        target.setVisible(false);
        target.setManaged(false);
        target.setText("");
    }
}
