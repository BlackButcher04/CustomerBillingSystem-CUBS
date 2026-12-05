package com.cubs.shell;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.ui.AppInfo;
import com.cubs.core.ui.ShellView;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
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
 * <p>Navigation is generated from {@link ModuleCode} rather than written as 13 buttons in
 * FXML, so adding or retiring a module updates the menu automatically. In M1 these buttons
 * will additionally be filtered by the signed-in role's View rights (CUBS_11).</p>
 */
@Component
public class ShellController implements ShellView {

    @FXML private VBox navBox;
    @FXML private StackPane contentArea;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private Label versionLabel;
    @FXML private Label roleChip;

    private final Map<ModuleCode, ToggleButton> navButtons = new EnumMap<>(ModuleCode.class);
    private final ToggleGroup navGroup = new ToggleGroup();
    private Consumer<ModuleCode> navigation = module -> {
    };

    @FXML
    private void initialize() {
        versionLabel.setText(AppInfo.displayVersion() + " · Firebird 5");
        roleChip.setText("Not signed in");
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

    private void buildNavigation() {
        ModuleCode.Section currentSection = null;

        for (ModuleCode module : ModuleCode.values()) {
            if (module.section() != currentSection) {
                currentSection = module.section();
                navBox.getChildren().add(sectionHeader(currentSection));
            }
            navBox.getChildren().add(navButton(module));
        }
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
