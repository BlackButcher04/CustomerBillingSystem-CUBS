package com.cubs.ui;

import com.cubs.CubApplication;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Owns the stage and swaps the three top-level screens: sign-in, forced
 * password change and the main shell.
 */
@Component
public class SceneRouter {

    private final ApplicationContext context;
    private Stage stage;

    public SceneRouter(ApplicationContext context) {
        this.context = context;
    }

    public void start(Stage stage) {
        this.stage = stage;
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        showLogin();
    }

    public void showLogin() {
        show("login.fxml", "Sign in");
    }

    public void showChangePassword() {
        show("change-password.fxml", "Change password");
    }

    public void showShell() {
        show("shell.fxml", "Dashboard");
    }

    private void show(String fxml, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    CubApplication.class.getResource("/fxml/" + fxml)));
            loader.setControllerFactory(context::getBean);
            Parent root = loader.load();

            Scene scene = new Scene(root, 1280, 800);
            scene.getStylesheets().addAll(
                    Objects.requireNonNull(CubApplication.class.getResource("/css/tokens.css")).toExternalForm(),
                    Objects.requireNonNull(CubApplication.class.getResource("/css/app.css")).toExternalForm());

            stage.setTitle(AppInfo.APP_NAME + " — " + title);
            stage.setScene(scene);
            stage.show();
            stage.setMaximized(true);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to open screen " + fxml, ex);
        }
    }
}
