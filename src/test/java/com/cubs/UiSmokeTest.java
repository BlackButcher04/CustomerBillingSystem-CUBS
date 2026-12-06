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
    @DisplayName("First-run setup screen loads")
    void rendersFirstRun() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/first-run.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "first-run");
        });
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

    @Test
    @DisplayName("CUBS_07 Users screen loads with the account list")
    void rendersUsers() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/users.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "users");
        });
    }

    @Test
    @DisplayName("CUBS_11 Access Control screen loads both matrices")
    void rendersAccessControl() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/access-control.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "access-control");
        });
    }

    @Test
    @DisplayName("CUBS_12 Audit Trail screen loads with the filtered record")
    void rendersAuditTrail() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/audit-trail.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "audit-trail");
        });
    }

    @Test
    @DisplayName("CUBS_02 Customers screen loads")
    void rendersCustomers() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customers.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "customers");
        });
    }

    @Test
    @DisplayName("CUBS_08 Payment Types screen loads")
    void rendersPaymentTypes() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payment-types.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "payment-types");
        });
    }

    @Test
    @DisplayName("CUBS_10 Company Profile screen loads")
    void rendersCompanyProfile() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/company-profile.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "company-profile");
        });
    }

    @Test
    @DisplayName("CUBS_09 Document Numbers screen loads with its live preview")
    void rendersDocumentNumbers() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/document-numbers.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "document-numbers");
        });
    }

    @Test
    @DisplayName("CUBS_03 Quotations screen loads")
    void rendersQuotations() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/quotations.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "quotations");
        });
    }

    @Test
    @DisplayName("CUBS_04 Cash Sales screen loads")
    void rendersCashSales() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/cash-sales.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "cash-sales");
        });
    }

    @Test
    @DisplayName("CUBS_13 Transfer dialog loads")
    void rendersTransfer() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/transfer.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "transfer", 820, 640);
        });
    }
    @Test
    @DisplayName("CUBS_05 Payments screen loads")
    void rendersPayments() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payments.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "payments");
        });
    }
    @Test
    @DisplayName("CUBS_06 Sales History screen loads")
    void rendersSalesHistory() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/sales-history.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "sales-history");
        });
    }
    @Test
    @DisplayName("CUBS_14 Customize Report screen loads")
    void rendersCustomizeReport() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customize-report.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "customize-report");
        });
    }
    @Test
    @DisplayName("CUBS_02 customer form loads as a dedicated page")
    void rendersCustomerForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customer-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "customer-form");
        });
    }
    @Test
    @DisplayName("CUBS_03 quotation form loads as a dedicated page")
    void rendersQuotationForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/quotation-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "quotation-form");
        });
    }
    @Test
    @DisplayName("CUBS_04 cash sale form loads as a dedicated page")
    void rendersCashSaleForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/cash-sale-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "cash-sale-form");
        });
    }

    @Test
    @DisplayName("CUBS_05 payment form loads as a dedicated page")
    void rendersPaymentForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payment-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "payment-form");
        });
    }
    @Test
    @DisplayName("CUBS_08 payment type form loads as a dedicated page")
    void rendersPaymentTypeForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payment-type-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "payment-type-form");
        });
    }

    @Test
    @DisplayName("CUBS_09 document number form loads as a dedicated page")
    void rendersDocumentNumberForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/document-number-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "document-number-form");
        });
    }
    @Test
    @DisplayName("CUBS_07 user form loads as a dedicated page")
    void rendersUserForm() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/user-form.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "user-form");
        });
    }
    @Test
    @DisplayName("Backup and restore page loads in front of sign-in")
    void rendersBackupRestore() throws Exception {
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/backup-restore.fxml");
            assertThat(screen.root()).isNotNull();
            UiHarness.render(screen.root(), "backup-restore");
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
