package com.cubs.shell;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.AppInfo;
import com.cubs.core.ui.SceneRouter;
import com.cubs.core.ui.ShellView;
import com.cubs.iam.auth.AuthService;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The application frame: brand, sidebar navigation, topbar and the content slot.
 *
 * <p>Navigation is generated from {@link ModuleCode} and filtered by the View right loaded at
 * sign-in, so a user cannot reach a module they have no right to. The Dashboard is always
 * offered because it is the post-login landing required by CUBS_01.</p>
 */
@Component
public class ShellController implements ShellView {

    @FXML private VBox navBox;
    @FXML private StackPane contentArea;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private Label versionLabel;
    @FXML private Label userNameLabel;
    @FXML private Label roleChip;
    @FXML private Button signOutButton;

    private final Map<ModuleCode, ToggleButton> navButtons = new EnumMap<>(ModuleCode.class);
    private final ToggleGroup navGroup = new ToggleGroup();

    private final SessionContext session;
    private final AuthService authService;
    private final SceneRouter router;

    private Consumer<ModuleCode> navigation = module -> {
    };

    public ShellController(SessionContext session, AuthService authService, SceneRouter router) {
        this.session = session;
        this.authService = authService;
        this.router = router;
    }

    @FXML
    private void initialize() {
        versionLabel.setText(AppInfo.displayVersion() + " " + (char) 183 + " Firebird 5"
                + "\nJava " + System.getProperty("java.version", "?")
                + " " + (char) 183 + " JavaFX " + System.getProperty("javafx.runtime.version", "?"));

        session.current().ifPresent(user -> {
            userNameLabel.setText(user.fullName());
            roleChip.setText(user.isAdmin() ? "Administrator" : "User");
        });

        buildNavigation();
    }

    @Override
    public void onNavigate(Consumer<ModuleCode> handler) {
        this.navigation = Objects.requireNonNull(handler, "handler");
    }

    @Override
    public void setPageHeader(String title, String subtitle) {
        pageTitle.setText(title);
        pageSubtitle.setText(subtitle);
    }

    @Override
    public void setContent(Node node) {
        contentArea.getChildren().setAll(node);
    }

    @Override
    public void highlight(ModuleCode active) {
        navButtons.forEach((module, button) -> button.setSelected(module == active));
    }

    @FXML
    private void onSignOut() {
        authService.signOut();
        router.showLogin();
    }

    private void buildNavigation() {
        ModuleCode.Section currentSection = null;
        int sectionCount = 0;

        for (ModuleCode module : ModuleCode.values()) {
            if (!isReachable(module)) {
                continue;
            }
            if (module.section() != currentSection) {
                currentSection = module.section();
                navBox.getChildren().add(sectionHeader(currentSection));
                sectionCount = 0;
            }
            navBox.getChildren().add(navButton(module));
            sectionCount++;
        }
    }

    /** Dashboard is always reachable; everything else needs its View right (CUBS_11). */
    private boolean isReachable(ModuleCode module) {
        return module == ModuleCode.DASHBOARD || session.canView(module);
    }

    private Label sectionHeader(ModuleCode.Section section) {
        Label header = new Label(section.label().toUpperCase(Locale.ROOT));
        header.getStyleClass().add("nav-section");
        header.setMaxWidth(Double.MAX_VALUE);
        return header;
    }

    private ToggleButton navButton(ModuleCode module) {
        ToggleButton button = new ToggleButton(module.label());
        button.getStyleClass().add("nav-item");
        button.setToggleGroup(navGroup);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> navigation.accept(module));
        navButtons.put(module, button);
        return button;
    }
}
