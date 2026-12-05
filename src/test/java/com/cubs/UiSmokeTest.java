package com.cubs;

import com.cubs.security.AuthService;
import com.cubs.security.SessionContext;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loads every Phase 1 FXML document on the JavaFX thread so missing fx:id
 * fields, bad imports and invalid CSS are caught by the build.
 */
@SpringBootTest
class UiSmokeTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AuthService authService;

    @Autowired
    private SessionContext session;

    @BeforeAll
    static void startJavaFx() {
        try {
            Platform.startup(() -> {
            });
            Platform.setImplicitExit(false);
        } catch (IllegalStateException alreadyStarted) {
            // The toolkit is already running in this JVM.
        }
    }

    @AfterAll
    static void stopJavaFx() {
        Platform.exit();
    }

    @Test
    void loadsLoginChangePasswordShellAndPlaceholder() throws Exception {
        load("login.fxml");

        authService.login("admin", "Admin@123");
        assertThat(session.isAuthenticated()).isTrue();

        load("change-password.fxml");
        load("shell.fxml");
        load("placeholder.fxml");
    }

    private void load(String fxml) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                        getClass().getResource("/fxml/" + fxml)));
                loader.setControllerFactory(context::getBean);
                Parent root = loader.load();

                Scene scene = new Scene(root);
                scene.getStylesheets().addAll(
                        Objects.requireNonNull(getClass().getResource("/css/tokens.css")).toExternalForm(),
                        Objects.requireNonNull(getClass().getResource("/css/app.css")).toExternalForm());
                root.applyCss();
                root.layout();
                snapshot(scene, fxml.replace(".fxml", ""));
            } catch (Throwable ex) {
                failure.set(ex);
            } finally {
                latch.countDown();
            }
        });

        assertThat(latch.await(30, TimeUnit.SECONDS))
                .as("JavaFX thread timed out loading " + fxml)
                .isTrue();
        if (failure.get() != null) {
            throw new AssertionError("Could not load " + fxml, failure.get());
        }
    }

    private void snapshot(Scene scene, String name) throws Exception {
        WritableImage fxImage = scene.snapshot(null);
        int width = (int) fxImage.getWidth();
        int height = (int) fxImage.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = fxImage.getPixelReader();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        File directory = new File("target/ui");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Could not create target/ui");
        }
        ImageIO.write(image, "png", new File(directory, name + ".png"));
    }
}
