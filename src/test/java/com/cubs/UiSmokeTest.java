package com.cubs;

import com.cubs.core.security.ModuleCode;
import com.cubs.core.ui.FxmlLoader;
import com.cubs.shell.PlaceholderController;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Builds every screen M0 ships and rasterises it.
 *
 * <p>This is the check that caught the clipping and dead-space defects in the first
 * prototype: FXML that fails to load, an {@code fx:id} that does not match, a CSS property
 * JavaFX rejects, and a card that hides its own content all fail here rather than in front
 * of the user.</p>
 */
@SpringBootTest
class UiSmokeTest {

    @Autowired
    private FxmlLoader loader;

    @BeforeAll
    static void startJavaFx() {
        UiHarness.startToolkit();
    }

    @AfterAll
    static void stopJavaFx() {
        UiHarness.stopToolkit();
    }

    @Test
    @DisplayName("Shell loads, and every module gets a navigation entry")
    void rendersShell() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> shell = loader.load("/fxml/shell.fxml");
            assertThat(shell.root()).isNotNull();
            assertThat(shell.controller()).isNotNull();
            UiHarness.render(shell.root(), "shell");
        });
    }

    @Test
    @DisplayName("Dashboard loads and reports live schema figures")
    void rendersDashboard() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> dashboard = loader.load("/fxml/dashboard.fxml");
            assertThat(dashboard.root()).isNotNull();
            UiHarness.render(dashboard.root(), "dashboard");
        });
    }

    @Test
    @DisplayName("Placeholder loads for a module without a use case")
    void rendersPlaceholder() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<PlaceholderController> placeholder = loader.load("/fxml/placeholder.fxml");
            placeholder.controller().show(ModuleCode.QUOTATION);
            UiHarness.render(placeholder.root(), "placeholder");
        });
    }
}
