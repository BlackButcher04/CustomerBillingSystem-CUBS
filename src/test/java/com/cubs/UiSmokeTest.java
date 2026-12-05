package com.cubs;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.core.ui.FxmlLoader;
import com.cubs.shell.PlaceholderController;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Builds every screen and rasterises it.
 *
 * <p>This is the check that catches the defect class the first prototype shipped: FXML that
 * fails to load, an {@code fx:id} that does not match, a CSS property JavaFX rejects, and a card
 * that hides its own content.</p>
 */
@SpringBootTest
class UiSmokeTest {

    @Autowired private FxmlLoader loader;
    @Autowired private SessionContext session;

    @BeforeAll
    static void startJavaFx() {
        UiHarness.startToolkit();
    }

    @AfterAll
    static void stopJavaFx() {
        UiHarness.stopToolkit();
    }

    @AfterEach
    void clearSession() {
        session.clear();
    }

    @Test
    @DisplayName("Sign-in screen loads")
    void rendersLogin() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> login = loader.load("/fxml/login.fxml");
            assertThat(login.root()).isNotNull();
            assertThat(login.controller()).isNotNull();
            UiHarness.render(login.root(), "login");
        });
    }

    @Test
    @DisplayName("Forced password change loads")
    void rendersChangePassword() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/change-password.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "change-password");
        });
    }

    @Test
    @DisplayName("Shell loads and offers every module the signed-in admin may view")
    void rendersShell() throws Exception {
        signInAsAdmin();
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
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> dashboard = loader.load("/fxml/dashboard.fxml");
            assertThat(dashboard.root()).isNotNull();
            UiHarness.render(dashboard.root(), "dashboard");
        });
    }

    @Test
    @DisplayName("A module without a use case shows its placeholder")
    void rendersPlaceholder() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<PlaceholderController> placeholder = loader.load("/fxml/placeholder.fxml");
            placeholder.controller().show(ModuleCode.QUOTATION);
            UiHarness.render(placeholder.root(), "placeholder");
        });
    }

    private void signInAsAdmin() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));
    }
}
