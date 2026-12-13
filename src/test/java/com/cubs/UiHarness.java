package com.cubs;

import com.cubs.core.ui.SceneRouter;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Test support for screen-level checks.
 *
 * <p>Every screen is actually constructed, styled and laid out on the JavaFX thread and then
 * rasterised to {@code target/ui}. That turns a missing {@code fx:id}, a bad import, an
 * invalid CSS property or a component that clips its children into a build failure plus a
 * picture to look at — the defect class that shipped silently in the first prototype.</p>
 */
final class UiHarness {

    private static final File OUTPUT = new File("target/ui");

    private UiHarness() {
    }

    /** Starts the JavaFX toolkit once per JVM. */
    static void startToolkit() {
        try {
            Platform.startup(() -> {
            });
            Platform.setImplicitExit(false);
        } catch (IllegalStateException alreadyRunning) {
            // A previous test in this JVM already started it.
        }
    }

    static void stopToolkit() {
        Platform.exit();
    }

    interface FxAction {
        void run() throws Exception;
    }

    /** Runs an action on the JavaFX thread and rethrows whatever it threw. */
    static void onFxThread(FxAction action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable throwable) {
                failure.set(throwable);
            } finally {
                latch.countDown();
            }
        });

        if (!latch.await(60, TimeUnit.SECONDS)) {
            throw new AssertionError("JavaFX thread timed out after 60s");
        }
        if (failure.get() != null) {
            throw new AssertionError("Screen failed to build", failure.get());
        }
    }

    /** Applies the application stylesheets to a root node at the given viewport size. */
    static Scene styledScene(Parent root, double width, double height) {
        Scene scene = new Scene(root, width, height);
        for (String stylesheet : SceneRouter.STYLESHEETS) {
            URL resource = Objects.requireNonNull(
                    UiHarness.class.getResource(stylesheet), "No stylesheet at " + stylesheet);
            scene.getStylesheets().add(resource.toExternalForm());
        }
        return scene;
    }

    /** Lays the root out at the design size (1440x900) and writes {@code target/ui/<name>.png}. */
    static void render(Parent root, String name) throws Exception {
        render(root, name, 1440, 900);
    }

    /** Lays the root out at an explicit size and writes {@code target/ui/<name>.png}. */
    static void render(Parent root, String name, double width, double height) throws Exception {
        Scene scene = styledScene(root, width, height);
        root.applyCss();
        root.layout();
        writePng(scene.snapshot(null), name);
    }

    /** Writes a snapshot taken from a live window's scene. */
    static void writeSnapshot(WritableImage snapshot, String name) throws Exception {
        writePng(snapshot, name);
    }

    private static void writePng(WritableImage snapshot, String name) throws Exception {
        if (!OUTPUT.exists() && !OUTPUT.mkdirs()) {
            throw new IllegalStateException("Could not create " + OUTPUT.getAbsolutePath());
        }

        int width = (int) snapshot.getWidth();
        int height = (int) snapshot.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = snapshot.getPixelReader();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(image, "png", new File(OUTPUT, name + ".png"));
    }
}
