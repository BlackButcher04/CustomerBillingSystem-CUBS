package com.cubs.core.ui;

import com.cubs.core.security.ModuleCode;
import com.cubs.masterdata.customer.ui.CustomerCodeFormatController;
import com.cubs.shell.PlaceholderController;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.List;
import java.util.Objects;

/**
 * Owns the window and moves between the three top-level screens: sign in, set a new password,
 * and the application shell.
 *
 * <p>The shell is loaded once per session and only its content area is swapped afterwards, so
 * navigation cannot leak state between screens.</p>
 */
@Component
public class SceneRouter {

    /**
     * Every stylesheet the application loads, in cascade order.
     *
     * <p>Public so that the screen tests can apply exactly the same set — a test harness with
     * its own copy of this list silently renders unstyled screens, which is how the missing
     * {@code screens.css} went unnoticed once already.</p>
     */
    public static final List<String> STYLESHEETS = List.of(
            "/css/tokens.css",
            "/css/base.css",
            "/css/components.css",
            "/css/screens.css");

    private static final double DEFAULT_WIDTH = 1440;
    private static final double DEFAULT_HEIGHT = 900;

    private final FxmlLoader loader;

    private Stage stage;
    private Scene scene;
    private ShellView shell;

    public SceneRouter(FxmlLoader loader) {
        this.loader = loader;
    }

    /**
     * @param setupRequired true when the database has no accounts and first-run setup must run
     */
    public void start(Stage primaryStage, boolean setupRequired) {
        this.stage = primaryStage;
        primaryStage.setMinWidth(1180);
        primaryStage.setMinHeight(760);

        this.scene = new Scene(new StackPane(), DEFAULT_WIDTH, DEFAULT_HEIGHT);
        STYLESHEETS.forEach(path -> scene.getStylesheets().add(stylesheet(path)));
        primaryStage.setScene(scene);

        // Opens filling the screen. This is deliberately setMaximized, not setFullScreen: a
        // full-screen stage hides the title bar and with it the Minimize, Maximize and Close
        // buttons, which the owner asked to keep. The minimum size above stays in force for
        // when the window is restored down.
        primaryStage.setMaximized(true);

        if (setupRequired) {
            showFirstRun();
        } else {
            showLogin();
        }
    }

    /** Shown once, while the database has no accounts: creates the first administrator. */
    public void showFirstRun() {
        this.shell = null;
        setRoot(loader.load("/fxml/first-run.fxml").root(), "Set up the system");
    }

    /** CUBS_01: the screen the application opens on. */
    public void showLogin() {
        this.shell = null;
        setRoot(loader.load("/fxml/login.fxml").root(), "Sign in");
    }

    /** CUBS_01 A-1: the forced change before the dashboard is shown. */
    public void showChangePassword() {
        setRoot(loader.load("/fxml/change-password.fxml").root(), "Set a new password");
    }

    /** After a successful sign-in or password change. */
    public void showShell() {
        FxmlLoader.Loaded<ShellView> loaded = loader.load("/fxml/shell.fxml");
        this.shell = loaded.controller();
        setRoot(loaded.root(), "Dashboard");
        shell.onNavigate(this::showModule);
        showModule(ModuleCode.DASHBOARD);
    }


    /**
     * Shows a dedicated screen in the shell's content area and hands back its controller, so the
     * caller can load the record it edits. The sidebar keeps the module highlighted, which is why
     * a form opened from a list still reads as being inside that module.
     */
    public <T> T showView(String fxml, String title, String subtitle) {
        FxmlLoader.Loaded<T> loaded = loader.load(fxml);
        if (shell != null) {
            shell.setPageHeader(title, subtitle);
            shell.setContent(loaded.root());
        }
        stage.setTitle(AppInfo.NAME + " · " + title);
        return loaded.controller();
    }

    /**
     * Refreshes the shell header when the record on screen changes, so the title never names a
     * document the form has moved away from. Used by forms after New, Edit and save.
     */
    public void updateHeader(String title, String subtitle) {
        if (shell != null) {
            shell.setPageHeader(title, subtitle);
        }
        if (stage != null) {
            stage.setTitle(AppInfo.NAME + " - " + title);
        }
    }
    /** Set by a form while a document is being created or edited. */
    private java.util.function.Supplier<Boolean> editInProgress;

    /** The shell asks before it navigates away from a document that is being written. */
    public void setEditInProgress(java.util.function.Supplier<Boolean> guard) {
        this.editInProgress = guard;
    }

    public void showModule(ModuleCode module) {
        if (editInProgress != null && Boolean.TRUE.equals(editInProgress.get())) {
            Dialogs.warning(stage, "Finish this document first",
                    "Save or cancel the current document before opening another screen.");
            return;
        }
        Objects.requireNonNull(module, "module");
        if (shell == null) {
            return;
        }
        shell.setPageHeader(module.label(), module.description());
        shell.setContent(viewFor(module));
        shell.highlight(module);
        stage.setTitle(AppInfo.NAME + " · " + module.label());
    }

    /**
     * Opens the customer code format settings from the Tools sidebar.
     *
     * <p>The page is not a module of its own: it keeps the Customers edit-right gate, so no new
     * access-control row is introduced.</p>
     */
    public void showCustomerCode() {
        if (editInProgress != null && Boolean.TRUE.equals(editInProgress.get())) {
            Dialogs.warning(stage, "Finish this document first",
                    "Save or cancel the current document before opening another screen.");
            return;
        }
        if (shell == null) {
            return;
        }
        FxmlLoader.Loaded<CustomerCodeFormatController> loaded =
                loader.load("/fxml/customer-code-format.fxml");
        shell.setPageHeader("Customer Code", "Prefix, format and sample for new customer codes");
        shell.setContent(loaded.root());
        loaded.controller().start();
        stage.setTitle(AppInfo.NAME + " · Customer Code");
    }

    private Node viewFor(ModuleCode module) {
        return switch (module) {
            case DASHBOARD -> loader.load("/fxml/dashboard.fxml").root();
            case CUSTOMER -> loader.load("/fxml/customers.fxml").root();
            case QUOTATION -> loader.load("/fxml/quotations.fxml").root();
            case CASH_SALES -> loader.load("/fxml/cash-sales.fxml").root();
            case PAYMENT -> loader.load("/fxml/payments.fxml").root();
            case SALES_HISTORY -> loader.load("/fxml/sales-history.fxml").root();
            case REPORT_TEMPLATE -> loader.load("/fxml/customize-report.fxml").root();
            case PAYMENT_TYPE -> loader.load("/fxml/payment-types.fxml").root();
            case COMPANY_PROFILE -> loader.load("/fxml/company-profile.fxml").root();
            case DOCUMENT_NUMBER -> loader.load("/fxml/document-numbers.fxml").root();
            case USER_MANAGEMENT -> loader.load("/fxml/users.fxml").root();
            case ACCESS_CONTROL -> loader.load("/fxml/access-control.fxml").root();
            case AUDIT_TRAIL -> loader.load("/fxml/audit-trail.fxml").root();
            default -> placeholder(module);
        };
    }

    private Node placeholder(ModuleCode module) {
        FxmlLoader.Loaded<PlaceholderController> loaded = loader.load("/fxml/placeholder.fxml");
        loaded.controller().show(module);
        return loaded.root();
    }

    private void setRoot(Parent root, String title) {
        scene.setRoot(root);
        stage.setTitle(AppInfo.NAME + " · " + title);
    }

    private static String stylesheet(String path) {
        URL resource = Objects.requireNonNull(
                SceneRouter.class.getResource(path), "No stylesheet at " + path);
        return resource.toExternalForm();
    }
}
