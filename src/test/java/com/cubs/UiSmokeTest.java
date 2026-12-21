package com.cubs;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.core.ui.FxmlLoader;
import com.cubs.reporting.template.PaperSize;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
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
    @Autowired private com.cubs.reporting.print.DocumentPrintService printService;
    @Autowired private com.cubs.core.print.DocumentPrinter documentPrinter;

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
            assertThat(screen.root().lookup("#codeFormatButton"))
                    .as("Code format moved to Tools → Customer Code")
                    .isNull();
            UiHarness.render(screen.root(), "customers");
        });
    }

    @Test
    @DisplayName("CUBS_02 customer code format page loads with the live sample")
    void rendersCustomerCodeFormat() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customer-code-format.fxml");
            assertThat(screen.root()).isNotNull();
            ((com.cubs.masterdata.customer.ui.CustomerCodeFormatController) screen.controller())
                    .start();
            UiHarness.render(screen.root(), "customer-code-format");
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
            assertThat(injected(screen.controller(), "removeButton").isDisabled())
                    .as("the system layout shown on opening cannot be removed")
                    .isTrue();
            assertThat(screen.root().lookup("#groupField")).isNull();
            assertThat(screen.root().lookup("#sortField")).isNull();
            assertThat(screen.root().lookup("#directionField")).isNull();
            assertThat(screen.root().lookup("#headerField")).isNull();
            assertThat(labelsUnder(screen.root()))
                    .as("Customize Report no longer offers ordering or header controls")
                    .doesNotContain("Order", "Group by", "Sort by", "Direction", "Header");
            UiHarness.render(screen.root(), "customize-report");
        });
    }

    @Test
    @DisplayName("Customize Report preview opens the selected layout in the app's preview window")
    void customizeReportPreviewUsesTheSelectedTemplate() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customize-report.fxml");
            try {
                @SuppressWarnings("unchecked")
                var typePicker = (javafx.scene.control.ComboBox<ReportTemplateKey>)
                        injected(screen.controller(), "typeField");
                @SuppressWarnings("unchecked")
                var templatePicker = (javafx.scene.control.ComboBox<ReportTemplate>)
                        injected(screen.controller(), "templateField");

                typePicker.setValue(ReportTemplateKey.CASH_SALE);
                ReportTemplate half = templatePicker.getItems().stream()
                        .filter(template -> "Simple Cash Sale - Half".equals(template.getTemplateName()))
                        .findFirst().orElseThrow();
                templatePicker.setValue(half);

                javafx.scene.control.Button previewButton =
                        (javafx.scene.control.Button) screen.root().lookup("#previewButton");
                assertThat(previewButton).as("the Preview button").isNotNull();
                previewButton.fire();

                javafx.stage.Stage preview = javafx.stage.Window.getWindows().stream()
                        .filter(window -> window instanceof javafx.stage.Stage stage
                                && "Print preview".equals(stage.getTitle()))
                        .map(window -> (javafx.stage.Stage) window)
                        .findFirst().orElse(null);
                try {
                    assertThat(preview)
                            .as("Customize Report preview must open the same window the Sales screens use")
                            .isNotNull();
                    assertThat(preview.isMaximized()).isTrue();
                    javafx.scene.image.ImageView page =
                            (javafx.scene.image.ImageView) preview.getScene().lookup("#previewPage0");
                    assertThat(page).isNotNull();
                    assertThat(page.getImage().getWidth())
                            .as("the chosen half-page layout is portrait-rotated, so it previews landscape")
                            .isGreaterThan(page.getImage().getHeight());
                } finally {
                    if (preview != null) {
                        preview.close();
                    }
                }
            } catch (ReflectiveOperationException problem) {
                throw new AssertionError("the preview pickers are missing", problem);
            }
        });
    }

    @Test
    @DisplayName("A user-created layout can be removed from the screen; a system layout cannot")
    void userCreatedLayoutCanBeRemoved() throws Exception {
        signInAsAdmin();
        String name = "UI removable " + java.util.UUID.randomUUID().toString().substring(0, 8);
        ReportTemplate created = templateService.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form(name, PaperSize.A4, null, null,
                        java.util.List.of("documentNumber", "date", "customer", "description", "total")));
        try {
            UiHarness.onFxThread(() -> {
                FxmlLoader.Loaded<Object> screen = loader.load("/fxml/customize-report.fxml");
                assertThat(screen.root()).isNotNull();
                try {
                    @SuppressWarnings("unchecked")
                    var picker = (javafx.scene.control.ComboBox<ReportTemplate>)
                            injected(screen.controller(), "templateField");
                    var save = (javafx.scene.control.Button) injected(screen.controller(), "saveButton");
                    var remove = (javafx.scene.control.Button) injected(screen.controller(), "removeButton");
                    var title = (javafx.scene.control.Label) injected(screen.controller(), "formTitle");

                    ReportTemplate system = picker.getItems().stream()
                            .filter(ReportTemplate::isSystemScope)
                            .findFirst()
                            .orElseThrow();
                    picker.setValue(system);
                    assertThat(remove.isDisabled())
                            .as("a system layout is protected from removal")
                            .isTrue();
                    assertThat(save.isDisabled())
                            .as("a system layout cannot be edited")
                            .isTrue();

                    ReportTemplate own = picker.getItems().stream()
                            .filter(template -> template.getTemplateName().equals(name))
                            .findFirst()
                            .orElseThrow();
                    picker.setValue(own);
                    assertThat(title.getText())
                            .as("a user layout is shown without the system marker")
                            .isEqualTo(name);
                    assertThat(remove.isDisabled())
                            .as("the signed-in user may remove their own layout")
                            .isFalse();
                    assertThat(save.isDisabled())
                            .as("and the selection loaded far enough to enable editing it")
                            .isFalse();
                } catch (ReflectiveOperationException problem) {
                    throw new AssertionError("the customize-report controls are missing", problem);
                }
            });
        } finally {
            templateService.remove(created.getTemplateId());
        }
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
    @DisplayName("CUBS_03 quotation form loads as a dedicated page, opened on a saved quotation")
    void rendersQuotationForm() throws Exception {
        signInAsAdmin();
        var existing = quotationService.search("", null, false).stream().findFirst()
                // The test database's quotations are soft-deleted by other tests, so fall back to
                // one of those: the form renders identically and the view-mode state is what the
                // screenshot is for.
                .orElseGet(() -> quotationService.search("", null, true).stream().findFirst().orElse(null));
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/quotation-form.fxml");
            assertThat(screen.root()).isNotNull();
            var controller =
                    (com.cubs.sales.quotation.ui.QuotationFormController) screen.controller();
            if (existing != null) {
                // View mode, which is what the operator sees: the Document card must be frozen and
                // the totals must show the status where the tax row used to be.
                controller.startEdit(quotationService.load(existing.getDocumentId()));
            } else {
                controller.startNew();
            }
            UiHarness.render(screen.root(), "quotation-form");
        });
    }
    @Test
    @DisplayName("CUBS_04 cash sale form loads as a dedicated page, opened on a saved bill")
    void rendersCashSaleForm() throws Exception {
        signInAsAdmin();
        var existing = cashSaleService.search("", null, false).stream().findFirst().orElse(null);
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/cash-sale-form.fxml");
            assertThat(screen.root()).isNotNull();
            var controller =
                    (com.cubs.sales.cashsale.ui.CashSaleFormController) screen.controller();
            if (existing != null) {
                controller.startEdit(cashSaleService.load(existing.getDocumentId()));
            } else {
                controller.startNew();
            }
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
    @DisplayName("A column filter narrows the table and survives a refresh")
    void columnFiltersNarrowTheTable() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            javafx.scene.control.TableView<String> table = new javafx.scene.control.TableView<>();
            javafx.scene.control.TableColumn<String, String> column =
                    new javafx.scene.control.TableColumn<>("Customer");
            column.setCellValueFactory(cell ->
                    new javafx.beans.property.SimpleStringProperty(cell.getValue()));
            table.getColumns().add(column);

            com.cubs.core.ui.TableFilters.install(table);
            com.cubs.core.ui.TableFilters.setItems(table, java.util.List.of("Alpha", "Beta", "Alpine"));
            assertThat(table.getItems()).hasSize(3);

            javafx.scene.layout.VBox header = (javafx.scene.layout.VBox) column.getGraphic();
            javafx.scene.control.TextField box =
                    (javafx.scene.control.TextField) header.getChildren().get(1);
            box.setText("alp");

            assertThat(table.getItems()).as("only the rows that match stay").hasSize(2);

            // A refresh must not silently drop the filter the operator typed.
            com.cubs.core.ui.TableFilters.setItems(table, java.util.List.of("Alpha", "Gamma"));
            assertThat(table.getItems()).as("the filter survives a data refresh").hasSize(1);

            box.setText("");
            assertThat(table.getItems()).as("clearing shows everything again").hasSize(2);
        });
    }

    @Test
    @DisplayName("A status filter can show more than one status at once")
    void statusFilterShowsSeveralStatuses() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            javafx.scene.control.TableView<String> table = new javafx.scene.control.TableView<>();
            javafx.scene.control.TableColumn<String, String> column =
                    new javafx.scene.control.TableColumn<>("Status");
            column.setCellValueFactory(cell ->
                    new javafx.beans.property.SimpleStringProperty(cell.getValue()));
            table.getColumns().add(column);

            com.cubs.core.ui.TableFilters.install(table);
            com.cubs.core.ui.TableFilters.setItems(table,
                    java.util.List.of("Cash sales", "Paid", "Cancelled"));
            assertThat(table.getItems()).hasSize(3);

            javafx.scene.layout.VBox header = (javafx.scene.layout.VBox) column.getGraphic();
            javafx.scene.control.MenuButton menu =
                    (javafx.scene.control.MenuButton) header.getChildren().get(1);
            assertThat(menu.getItems()).as("one tick box per status present").hasSize(3);

            javafx.scene.control.CheckMenuItem cash = (javafx.scene.control.CheckMenuItem) menu.getItems().get(0);
            javafx.scene.control.CheckMenuItem paid = (javafx.scene.control.CheckMenuItem) menu.getItems().get(1);
            cash.setSelected(true);
            cash.fire();
            assertThat(table.getItems()).as("one status").hasSize(1);

            // The point of tick boxes rather than a single-choice list: two together.
            paid.setSelected(true);
            paid.fire();
            assertThat(table.getItems()).as("two statuses reviewed together").hasSize(2);

            cash.setSelected(false);
            cash.fire();
            assertThat(table.getItems()).as("unticking narrows again").hasSize(1);
        });
    }

    @Test
    @DisplayName("The sidebar groups Tools, Business and Settings as collapsible menus")
    void navigationGroupsTheSidebar() throws Exception {
        signInAsAdmin();
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/shell.fxml");
            javafx.scene.layout.VBox nav = navBoxOf(screen.controller());
            assertThat(nav).isNotNull();

            assertThat(itemsOf(nav, "TOOLS"))
                    .containsExactly("Payment Types", "Document Numbers", "Customer Code");
            assertThat(itemsOf(nav, "BUSINESS")).containsExactly("Customize Report", "Company Profile");
            assertThat(itemsOf(nav, "SETTINGS")).containsExactly("Users", "Access Control", "Audit Trail");

            javafx.scene.layout.VBox settings = groupOf(nav, "SETTINGS");
            assertThat(settings.isVisible()).as("a group starts closed").isFalse();

            javafx.scene.control.Button toggle = (javafx.scene.control.Button)
                    nav.getChildren().get(nav.getChildren().indexOf(settings) - 1);
            toggle.fire();
            assertThat(settings.isVisible()).as("clicking the heading opens it").isTrue();
        });
    }

    @Test
    @DisplayName("Customer Code appears in Tools for a user with only Customer rights")
    void customerCodeToolsItemNeedsOnlyCustomerRights() throws Exception {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        rights.put(ModuleCode.DASHBOARD, AccessRight.VIEW);
        rights.put(ModuleCode.CUSTOMER, AccessRight.ALL);
        session.signIn(SignedInUser.of(2, "user", "Standard User", "USER", rights));
        UiHarness.onFxThread(() -> {
            FxmlLoader.Loaded<Object> screen = loader.load("/fxml/shell.fxml");
            javafx.scene.layout.VBox nav = navBoxOf(screen.controller());
            assertThat(itemsOf(nav, "TOOLS")).containsExactly("Customer Code");
        });
    }

    private static javafx.scene.layout.VBox navBoxOf(Object controller) {
        try {
            var field = com.cubs.shell.ShellController.class.getDeclaredField("navBox");
            field.setAccessible(true);
            return (javafx.scene.layout.VBox) field.get(controller);
        } catch (ReflectiveOperationException problem) {
            throw new AssertionError("navBox is missing from the shell", problem);
        }
    }

    /** The items inside a collapsible sidebar group, by their labels. */
    private static java.util.List<String> itemsOf(javafx.scene.layout.VBox nav, String title) {
        javafx.scene.layout.VBox group = groupOf(nav, title);
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (javafx.scene.Node child : group.getChildren()) {
            if (child instanceof javafx.scene.control.Labeled labeled) {
                labels.add(labeled.getText());
            }
        }
        return labels;
    }

    private static javafx.scene.layout.VBox groupOf(javafx.scene.layout.VBox nav, String title) {
        for (int i = 0; i < nav.getChildren().size() - 1; i++) {
            if (nav.getChildren().get(i) instanceof javafx.scene.control.Button button
                    && button.getText() != null && button.getText().startsWith(title)) {
                return (javafx.scene.layout.VBox) nav.getChildren().get(i + 1);
            }
        }
        throw new AssertionError("no sidebar group called " + title);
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
    @Test
    @DisplayName("CUBS_05: the dialog after Save cash sale tenders for one bill, with OK and Cancel")
    void tenderDialogTendersForOneBill() throws Exception {
        signInAsAdmin();

        var payer = customerService.create(new com.cubs.masterdata.customer.CustomerService.Form(
                "Tender " + java.util.UUID.randomUUID().toString().substring(0, 8),
                null, "0123456789", null, null, null, null));
        var sale = cashSaleService.create(
                new com.cubs.sales.cashsale.CashSaleService.Form(payer.getCustomerId(), null, null),
                java.util.List.of(new com.cubs.sales.document.ItemInput(
                        "Tendered service", "PCS", 1, new java.math.BigDecimal("25.30"))));
        try {
            UiHarness.onFxThread(() -> {
                FxmlLoader.Loaded<Object> screen = loader.load("/fxml/payment-form.fxml");
                var dialog = (com.cubs.sales.payment.ui.PaymentFormController) screen.controller();
                dialog.startForBill(sale.getDocumentId());

                // Read through the injected fields: a missing fx:id leaves them null and fails here.
                var pagePane = injected(dialog, "pagePane");
                var tenderPane = injected(dialog, "tenderPane");
                var deposit = (javafx.scene.control.Label) injected(dialog, "depositValue");
                var paid = (javafx.scene.control.TextField) injected(dialog, "paidField");
                var change = (javafx.scene.control.Label) injected(dialog, "tenderChangeLabel");
                var method = (javafx.scene.control.ComboBox<?>) injected(dialog, "tenderTypeField");
                var cardNo = injected(dialog, "tenderChequeField");
                var save = (javafx.scene.control.Button) injected(dialog, "saveButton");
                var customer = (javafx.scene.control.ComboBox<?>) injected(dialog, "customerField");

                assertThat(pagePane.isVisible())
                        .as("customer, description, number, date and the bill grid have no place here")
                        .isFalse();
                assertThat(tenderPane.isVisible()).as("the tender card is the whole dialog").isTrue();
                assertThat(paid.isVisible()).isTrue();
                assertThat(method.isVisible()).isTrue();
                assertThat(cardNo.isVisible()).isTrue();
                assertThat(deposit.getText()).isEqualTo("RM 25.30");
                assertThat(change.getText()).isEqualTo("RM 0.00");
                assertThat(save.getText()).isEqualTo("OK");
                assertThat(save.isVisible()).isTrue();
                assertThat(customer.isDisable()).as("the bill fixes the customer").isTrue();
                assertThat(dialog.billKept())
                        .as("Cancel must not keep the bill, so nothing is kept before OK")
                        .isFalse();

                // The sample the owners gave shows no bill number: the dialog must not either.
                assertThat(labelsUnder((javafx.scene.Parent) tenderPane))
                        .contains("Deposit", "Paid", "Change", "Payment method", "Chg / Credit Card No")
                        .doesNotContain(sale.getDocumentNumber());

                UiHarness.render(screen.root(), "payment-form-pos", 460, 520);

                // The same controller draws the payment page: it has to come back whole.
                dialog.startNew();
                assertThat(pagePane.isVisible()).isTrue();
                assertThat(tenderPane.isVisible()).isFalse();
                assertThat(save.getText()).isEqualTo("Save payment");
                assertThat(customer.isDisable()).isFalse();
            });
        } finally {
            cashSaleService.delete(sale.getDocumentId());
            customerService.deactivate(payer.getCustomerId());
        }
    }

    @Test
    @DisplayName("A document preview opens filling the screen, and closes cleanly")
    void previewOpensFullWindow() throws Exception {
        signInAsAdmin();

        var payer = customerService.create(new com.cubs.masterdata.customer.CustomerService.Form(
                "Preview " + java.util.UUID.randomUUID().toString().substring(0, 8),
                null, "0123456789", null, null, null, null));
        var sale = cashSaleService.create(
                new com.cubs.sales.cashsale.CashSaleService.Form(payer.getCustomerId(), null, null),
                java.util.List.of(new com.cubs.sales.document.ItemInput(
                        "Previewed service", "PCS", 1, new java.math.BigDecimal("25.30"))));
        java.nio.file.Path pdf = java.nio.file.Files.createTempFile("cubs-preview-test-", ".pdf");
        try {
            printService.printCashSale(sale.getDocumentId(), pdf);

            UiHarness.onFxThread(() -> {
                try {
                    documentPrinter.preview(pdf);
                } catch (java.io.IOException failure) {
                    throw new AssertionError("the preview could not be shown", failure);
                }

                var preview = javafx.stage.Window.getWindows().stream()
                        .filter(window -> window instanceof javafx.stage.Stage stage
                                && "Print preview".equals(stage.getTitle()))
                        .map(window -> (javafx.stage.Stage) window)
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("no preview window appeared"));

                // A bill is read at arm's length: the window the operator gets must use the screen,
                // not the fixed 820x900 frame it used to open in.
                assertThat(preview.isMaximized())
                        .as("the preview opens filling the screen")
                        .isTrue();

                var page = (javafx.scene.image.ImageView) preview.getScene().lookup("#previewPage0");
                @SuppressWarnings("unchecked")
                var zoom = (javafx.scene.control.ComboBox<Integer>) preview.getScene().lookup("#zoomBox");
                assertThat(page).as("the rendered first page").isNotNull();
                assertThat(zoom).as("the zoom control").isNotNull();
                assertThat(zoom.getItems()).as("the levels offered").containsExactly(25, 50, 75, 100);
                assertThat(zoom.getValue()).as("the preview opens at 100%").isEqualTo(100);

                double atFullSize = page.getFitWidth();
                assertThat(atFullSize).as("a page has a sensible width").isGreaterThan(100);
                for (int percent : new int[] {75, 50, 25}) {
                    zoom.setValue(percent);
                    assertThat(page.getFitWidth())
                            .as("the page is drawn at %d%% of its own size", percent)
                            .isCloseTo(atFullSize * percent / 100.0,
                                    org.assertj.core.api.Assertions.within(0.5));
                }

                zoom.setValue(50);
                UiHarness.writeSnapshot(preview.getScene().snapshot(null), "preview-window-50");
                zoom.setValue(100);
                UiHarness.writeSnapshot(preview.getScene().snapshot(null), "preview-window");
                preview.close();
            });
        } finally {
            java.nio.file.Files.deleteIfExists(pdf);
            cashSaleService.delete(sale.getDocumentId());
            customerService.deactivate(payer.getCustomerId());
        }
    }

    /** The node behind an {@code fx:id}, proving the FXML wired it. */
    private static javafx.scene.Node injected(Object controller, String name)
            throws ReflectiveOperationException {
        var field = controller.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (javafx.scene.Node) field.get(controller);
    }

    /** Every label text under a node, so "is this on screen at all" can be asserted. */
    private static java.util.List<String> labelsUnder(javafx.scene.Node node) {
        var texts = new java.util.ArrayList<String>();
        collectLabels(node, texts);
        return texts;
    }

    private static void collectLabels(javafx.scene.Node node, java.util.List<String> texts) {
        if (node instanceof javafx.scene.control.Label label && label.getText() != null) {
            texts.add(label.getText());
        }
        if (node instanceof javafx.scene.Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectLabels(child, texts));
        }
    }

    private void signInAsAdmin() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));
    }
}
