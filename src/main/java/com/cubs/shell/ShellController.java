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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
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
 *
 * <p>A section marked collapsible — Tools, Business, Settings — renders as a heading that opens
 * and closes its items, so the rarely used groups stay out of the way without hiding them. A
 * group opens by itself when the page inside it is the active one, so the highlight is never
 * hidden behind a closed heading.</p>
 */
@Component
public class ShellController implements ShellView {

    private static final String CLOSED_MARK = "  \u25B8";
    private static final String OPEN_MARK = "  \u25BE";

    @FXML private VBox navBox;
    @FXML private StackPane contentArea;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private Label versionLabel;
    @FXML private Label userNameLabel;
    @FXML private Label roleChip;
    @FXML private Button signOutButton;

    private final Map<ModuleCode, ToggleButton> navButtons = new EnumMap<>(ModuleCode.class);
    private final Map<ModuleCode.Section, VBox> groupItems = new EnumMap<>(ModuleCode.Section.class);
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

        // A closed group must not hide the page the operator is standing on.
        VBox items = groupItems.get(active.section());
        if (items != null && !items.isVisible()) {
            setGroupOpen(active.section(), items, true);
        }
    }

    @FXML
    private void onSignOut() {
        authService.signOut();
        router.showLogin();
    }

    private void buildNavigation() {
        for (ModuleCode.Section section : ModuleCode.Section.values()) {
            List<ModuleCode> modules = new ArrayList<>();
            for (ModuleCode module : ModuleCode.values()) {
                if (module.section() == section && isReachable(module)) {
                    modules.add(module);
                }
            }
            boolean showCustomerCode = section == ModuleCode.Section.TOOLS
                    && session.canEdit(ModuleCode.CUSTOMER);
            if (modules.isEmpty() && !showCustomerCode) {
                continue;
            }
            VBox group = startSection(section);
            for (ModuleCode module : modules) {
                group.getChildren().add(navButton(module));
            }
            if (showCustomerCode) {
                group.getChildren().add(customerCodeButton());
            }
        }
    }

    /** Starts a section: a plain heading, or a heading whose items open and close. */
    private VBox startSection(ModuleCode.Section section) {
        if (!section.collapsible()) {
            navBox.getChildren().add(sectionHeader(section));
            return navBox;
        }

        VBox items = new VBox();
        items.getStyleClass().add("nav-group");
        Button toggle = groupToggle(section, items);
        navBox.getChildren().addAll(toggle, items);
        groupItems.put(section, items);
        return items;
    }

    private Button groupToggle(ModuleCode.Section section, VBox items) {
        Button toggle = new Button();
        toggle.getStyleClass().addAll("nav-section", "nav-section-toggle");
        toggle.setMaxWidth(Double.MAX_VALUE);
        toggle.setAlignment(Pos.CENTER_LEFT);
        toggle.setOnAction(event -> setGroupOpen(section, items, !items.isVisible()));
        // The link must exist before the first setGroupOpen, which writes the heading's text.
        items.setUserData(toggle);
        setGroupOpen(section, items, false);
        return toggle;
    }

    private void setGroupOpen(ModuleCode.Section section, VBox items, boolean open) {
        items.setVisible(open);
        items.setManaged(open);
        if (items.getUserData() instanceof Button toggle) {
            toggle.setText(section.label().toUpperCase(Locale.ROOT)
                    + (open ? OPEN_MARK : CLOSED_MARK));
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

    /**
     * The customer code format is a Tools shortcut, not a module of its own: it keeps the
     * Customer edit-right gate and adds no access-control row.
     */
    private ToggleButton customerCodeButton() {
        ToggleButton button = new ToggleButton("Customer Code");
        button.getStyleClass().add("nav-item");
        button.setToggleGroup(navGroup);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> {
            button.setSelected(true);
            router.showCustomerCode();
        });
        return button;
    }
}
