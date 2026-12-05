package com.cubs.core.ui;

import com.cubs.core.security.ModuleCode;
import com.cubs.shell.PlaceholderController;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.List;
import java.util.Objects;

/**
 * Owns the window and swaps the workspaces inside it.
 *
 * <p>The shell (sidebar, topbar) is loaded once and never rebuilt, so navigation cannot leak
 * state between screens: only the content area is replaced.</p>
 */
@Component
public class SceneRouter {

    private static final List<String> STYLESHEETS = List.of(
            "/css/tokens.css",
            "/css/base.css",
            "/css/components.css");

    private static final double DEFAULT_WIDTH = 1440;
    private static final double DEFAULT_HEIGHT = 900;

    private final FxmlLoader loader;

    private ShellView shell;
    private Stage stage;

    public SceneRouter(FxmlLoader loader) {
        this.loader = loader;
    }

    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        primaryStage.setMinWidth(1120);
        primaryStage.setMinHeight(720);

        FxmlLoader.Loaded<ShellView> loaded = loader.load("/fxml/shell.fxml");
        this.shell = loaded.controller();

        Scene scene = new Scene(loaded.root(), DEFAULT_WIDTH, DEFAULT_HEIGHT);
        STYLESHEETS.forEach(path -> scene.getStylesheets().add(stylesheet(path)));
        primaryStage.setScene(scene);

        shell.onNavigate(this::showModule);
        showModule(ModuleCode.DASHBOARD);
    }

    public void showModule(ModuleCode module) {
        Objects.requireNonNull(module, "module");
        shell.setPageHeader(module.label(), module.description());
        shell.setContent(viewFor(module));
        shell.highlight(module);
        stage.setTitle(AppInfo.NAME + " · " + module.label());
    }

    private Node viewFor(ModuleCode module) {
        if (module == ModuleCode.DASHBOARD) {
            return loader.load("/fxml/dashboard.fxml").root();
        }
        FxmlLoader.Loaded<PlaceholderController> loaded = loader.load("/fxml/placeholder.fxml");
        loaded.controller().show(module);
        return loaded.root();
    }

    private static String stylesheet(String path) {
        URL resource = Objects.requireNonNull(
                SceneRouter.class.getResource(path), "No stylesheet at " + path);
        return resource.toExternalForm();
    }
}
