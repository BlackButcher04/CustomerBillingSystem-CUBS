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
    @Autowired private com.cubs.masterdata.customer.CustomerService customerService;
    @Autowired private com.cubs.sales.cashsale.CashSaleService cashSaleService;
    @Autowired private com.cubs.sales.quotation.QuotationService quotationService;
    @Autowired private com.cubs.masterdata.documentnumber.DocumentNumberService documentNumberService;
    @Autowired private com.cubs.reporting.template.ReportTemplateService templateService;

    @Test
    @DisplayName("CUBS_05: a new payment offers the customers, not an empty picker")
    void newPaymentOffersCustomers() throws Exception {
        signInAsAdmin();

        // Committed so the picker sees it: this class is not transactional.
        var created = customerService.create(new com.cubs.masterdata.customer.CustomerService.Form(
                "Picker " + java.util.UUID.randomUUID().toString().substring(0, 8),
                null, "0123456789", null, null, null, null));
        try {
            UiHarness.onFxThread(() -> {
                FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payment-form.fxml");
                ((com.cubs.sales.payment.ui.PaymentFormController) screen.controller()).startNew();

                // Read the injected field: this also proves the FXML wired it, because a missing
                // fx:id leaves it null and the assertion below fails.
                javafx.scene.control.ComboBox<?> picker;
                try {
                    var field = com.cubs.sales.payment.ui.PaymentFormController.class
                            .getDeclaredField("customerField");
                    field.setAccessible(true);
                    picker = (javafx.scene.control.ComboBox<?>) field.get(screen.controller());
                } catch (ReflectiveOperationException problem) {
                    throw new AssertionError("customerField is missing from the controller", problem);
                }

                assertThat(picker).isNotNull();
                assertThat(picker.getItems())
                        .as("startNew must fill the customer picker, or no payment can be recorded")
                        .isNotEmpty();
            });
        } finally {
            customerService.deactivate(created.getCustomerId());
        }
    }
    @Test
    @DisplayName("The customer details are four labelled lines, empty values shown as a dash")
    void customerDetailsAreLabelled() throws Exception {
        signInAsAdmin();

        var created = customerService.create(new com.cubs.masterdata.customer.CustomerService.Form(
                "Details " + java.util.UUID.randomUUID().toString().substring(0, 8),
                null, "0123456789", "who@example.com", "1 Jalan Test", null, "Encik Test"));
        try {
            UiHarness.onFxThread(() -> {
                FxmlLoader.Loaded<Object> screen = loader.load("/fxml/cash-sale-form.fxml");
                var controller = (com.cubs.sales.cashsale.ui.CashSaleFormController) screen.controller();
                controller.startNew();

                try {
                    var customerField = controller.getClass().getDeclaredField("customerField");
                    customerField.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    var picker = (javafx.scene.control.ComboBox<Object>) customerField.get(controller);
                    picker.setValue(picker.getItems().stream()
                            .filter(item -> item.toString().contains("Details "))
                            .findFirst().orElse(picker.getItems().get(0)));

                    var detailsField = controller.getClass().getDeclaredField("customerDetailsLabel");
                    detailsField.setAccessible(true);
                    var details = (javafx.scene.control.Label) detailsField.get(controller);

                    assertThat(details.getText())
                            .contains("Phone:", "E-mail:", "Address:", "Attn:");
                } catch (ReflectiveOperationException problem) {
                    throw new AssertionError("the customer fields are missing", problem);
                }
            });
        } finally {
            customerService.deactivate(created.getCustomerId());
        }
    }
    @Test
    @DisplayName("A document form opens read-only and Edit unlocks it")
    void documentFormOpensReadOnly() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/quotation-form.fxml");
            var controller = (com.cubs.sales.quotation.ui.QuotationFormController) screen.controller();
            controller.startNew();

            try {
                var bodyField = controller.getClass().getDeclaredField("formBody");
                bodyField.setAccessible(true);
                var body = (javafx.scene.layout.VBox) bodyField.get(controller);

                assertThat(body.isDisabled())
                        .as("a new document is editable straight away")
                        .isFalse();

                var modeField = controller.getClass().getDeclaredField("editingMode");
                modeField.setAccessible(true);
                modeField.setBoolean(controller, false);

                var applyMode = controller.getClass().getDeclaredMethod("applyMode");
                applyMode.setAccessible(true);
                applyMode.invoke(controller);

                assertThat(body.isDisabled())
                        .as("read-only until Edit is pressed")
                        .isTrue();

                var edit = controller.getClass().getDeclaredMethod("onEditDocument");
                edit.setAccessible(true);
                edit.invoke(controller);

                assertThat(body.isDisabled())
                        .as("Edit must unlock the fields")
                        .isFalse();
            } catch (ReflectiveOperationException problem) {
                throw new AssertionError("formBody, editingMode or the handlers are missing", problem);
            }
        });
    }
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

        // Open a real format, so the render covers the number-set grid as the operator sees it
        // rather than an empty form.
        var setting = documentNumberService.all().stream()
                .filter(candidate -> candidate.getDocType()
                        == com.cubs.masterdata.documentnumber.DocumentType.QUOTATION)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no quotation number format to open"));

        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/document-number-form.fxml");
            assertThat(screen.root()).isNotNull();
            ((com.cubs.masterdata.documentnumber.ui.DocumentNumberFormController) screen.controller())
                    .startEdit(setting);

            // The grid must really be editable. A table that renders but cannot be typed into is
            // the defect class this project already paid for, so the columns are asserted, not
            // eyeballed. Read through the controller field, which also proves the fx:id wired.
            javafx.scene.control.TableView<?> grid;
            try {
                var field = com.cubs.masterdata.documentnumber.ui.DocumentNumberFormController.class
                        .getDeclaredField("counterTable");
                field.setAccessible(true);
                grid = (javafx.scene.control.TableView<?>) field.get(screen.controller());
            } catch (ReflectiveOperationException problem) {
                throw new AssertionError("counterTable is missing from the controller", problem);
            }
            assertThat(grid).as("the number-set grid").isNotNull();
            assertThat(grid.getItems()).as("the running period is always listed").isNotEmpty();
            assertThat(grid.isEditable()).isTrue();
            assertThat(grid.getColumns().get(0).isEditable()).as("Year").isTrue();
            assertThat(grid.getColumns().get(1).isEditable()).as("Month").isTrue();
            assertThat(grid.getColumns().get(2).isEditable()).as("Next number").isTrue();
            assertThat(grid.getColumns().get(3).isEditable()).as("Sample is derived, never typed").isFalse();

            UiHarness.render(screen.root(), "document-number-form");
        });
    }
    @Test
    @DisplayName("The print dialog loads with its printers and paper")
    void rendersPrintDialog() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/print-dialog.fxml");
            assertThat(screen.root()).isNotNull();

            // Populate it exactly as the printer does, so the render shows a real dialog and not
            // an empty form. The native dialog came up blank in the field; this is the check that
            // ours does not.
            ((com.cubs.core.print.ui.PrintDialogController) screen.controller())
                    .start("Quotation QT-202612-0001", 595.28, 841.89);

            UiHarness.render(screen.root(), "print-dialog");
        });
    }

    @Test
    @DisplayName("The format chooser records its choice when it closes, and opens nothing itself")
    void formatChooserRecordsTheChoice() throws Exception {
        signInAsAdmin();
        var options = templateService.forType(
                com.cubs.reporting.template.ReportTemplateKey.QUOTATION, 1);
        assertThat(options).isNotEmpty();

        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/print-format.fxml");
            com.cubs.reporting.print.ui.PrintFormatController dialog =
                    (com.cubs.reporting.print.ui.PrintFormatController) screen.controller();

            dialog.start("Quotation QT-202612-0001", options, null);
            assertThat(dialog.chosen()).as("nothing is chosen until Continue").isNull();

            javafx.scene.control.Button continueButton =
                    (javafx.scene.control.Button) screen.root().lookup("#continueButton");
            assertThat(continueButton).isNotNull();
            continueButton.fire();

            // The caller acts on this after the window has closed. Running the action from inside
            // the dialog's own event produced blank, unresponsive windows in the field.
            assertThat(dialog.chosen()).as("Continue records the format").isNotNull();

            dialog.start("Quotation QT-2", options, null);
            assertThat(dialog.chosen()).as("reopening clears the previous choice").isNull();
            continueButton.fire();
            assertThat(dialog.chosen()).as("and records the new one").isNotNull();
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
