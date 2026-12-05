package com.cubs.ui;

import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.ModuleCode;
import com.cubs.domain.security.Role;
import com.cubs.security.AuthService;
import com.cubs.security.SessionContext;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

@Component
public class ShellController {

    private final ApplicationContext context;
    private final SessionContext session;
    private final AuthService authService;
    private final SceneRouter router;
    private final Map<ModuleCode, Button> navButtons = new EnumMap<>(ModuleCode.class);

    @FXML
    private VBox workspaceNav;

    @FXML
    private VBox adminNav;

    @FXML
    private VBox adminSection;

    @FXML
    private StackPane contentArea;

    @FXML
    private Label pageTitleLabel;

    @FXML
    private Label userNameLabel;

    @FXML
    private Label roleBadge;

    public ShellController(ApplicationContext context,
                           SessionContext session,
                           AuthService authService,
                           SceneRouter router) {
        this.context = context;
        this.session = session;
        this.authService = authService;
        this.router = router;
    }

    @FXML
    public void initialize() {
        if (!session.isAuthenticated()) {
            Platform.runLater(router::showLogin);
            return;
        }

        AppUser user = session.getUser();
        userNameLabel.setText(user.getFullName());
        roleBadge.setText(user.getRole().name());
        roleBadge.getStyleClass().add(user.getRole() == Role.ADMIN
                ? "role-badge-admin" : "role-badge-user");

        buildNavigation();
        navigate(ModuleCode.DASHBOARD);
    }

    private void buildNavigation() {
        workspaceNav.getChildren().clear();
        adminNav.getChildren().clear();

        addNav(workspaceNav, ModuleCode.DASHBOARD);
        addNav(workspaceNav, ModuleCode.CUSTOMER);
        addNav(workspaceNav, ModuleCode.QUOTATION);
        addNav(workspaceNav, ModuleCode.CASH_SALES);
        addNav(workspaceNav, ModuleCode.PAYMENT);
        addNav(workspaceNav, ModuleCode.SALES_HISTORY);
        addNav(workspaceNav, ModuleCode.REPORT_TEMPLATE);

        addNav(adminNav, ModuleCode.USER_MANAGEMENT);
        addNav(adminNav, ModuleCode.PAYMENT_TYPE);
        addNav(adminNav, ModuleCode.DOCUMENT_NUMBER);
        addNav(adminNav, ModuleCode.COMPANY_PROFILE);
        addNav(adminNav, ModuleCode.ACCESS_CONTROL);
        addNav(adminNav, ModuleCode.AUDIT_TRAIL);

        boolean showAdmin = !adminNav.getChildren().isEmpty();
        adminSection.setVisible(showAdmin);
        adminSection.setManaged(showAdmin);
    }

    private void addNav(VBox container, ModuleCode module) {
        if (!session.hasView(module)) {
            return;
        }
        Button button = new Button(module.title());
        button.getStyleClass().add("nav-item");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> navigate(module));
        container.getChildren().add(button);
        navButtons.put(module, button);
    }

    private void navigate(ModuleCode module) {
        navButtons.forEach((candidate, button) -> {
            button.getStyleClass().remove("nav-item-active");
            if (candidate == module) {
                button.getStyleClass().add("nav-item-active");
            }
        });

        pageTitleLabel.setText(module.title());
        if (module == ModuleCode.DASHBOARD) {
            load("dashboard.fxml", null);
        } else {
            load("placeholder.fxml", module);
        }
    }

    private void load(String fxml, ModuleCode module) {
        try {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    ShellController.class.getResource("/fxml/" + fxml)));
            loader.setControllerFactory(context::getBean);
            Parent view = loader.load();
            if (module != null) {
                PlaceholderController controller = loader.getController();
                controller.setContent(module.title(), messageFor(module));
            }
            contentArea.getChildren().setAll(view);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to open " + fxml, ex);
        }
    }

    private String messageFor(ModuleCode module) {
        return switch (module) {
            case CUSTOMER -> "Customer management — add, edit, deactivate and search customers — is the next Phase 2 screen.";
            case QUOTATION -> "Quotation entry, editing and the item grid are part of Phase 3.";
            case CASH_SALES -> "Cash sales and the quotation-to-cash-sale transfer are part of Phase 3.";
            case PAYMENT -> "Knockoff payments, oldest-first allocation and receipts are part of Phase 4.";
            case SALES_HISTORY -> "Filtered sales history and Excel/PDF downloads are part of Phase 5.";
            case REPORT_TEMPLATE -> "Report layouts, column selection and print previews are part of Phase 5.";
            case USER_MANAGEMENT -> "User registration, editing and temporary-password reset arrive in Phase 2.";
            case PAYMENT_TYPE -> "Payment type maintenance arrives in Phase 2.";
            case DOCUMENT_NUMBER -> "Document number formats and the live next-number preview arrive in Phase 2.";
            case COMPANY_PROFILE -> "The company profile and printed header arrive in Phase 2.";
            case ACCESS_CONTROL -> "The two-tab access-control matrix arrives in Phase 2.";
            case AUDIT_TRAIL -> "The audit trail viewer and exports arrive in Phase 5.";
            default -> "This module is not available yet.";
        };
    }

    @FXML
    private void onLogout() {
        authService.logout();
        router.showLogin();
    }
}
