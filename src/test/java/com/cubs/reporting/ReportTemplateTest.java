package com.cubs.reporting;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.reporting.template.PaperSize;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CUBS_14: the layout rules.
 *
 * <p>The four system templates are seeded by V2, so the tests always have a baseline to fall back
 * on. User templates are created and removed inside the rolled-back transaction.</p>
 */
@SpringBootTest
@Transactional
class ReportTemplateTest {

    private static final List<String> QUOTATION_FIELDS =
            List.of("documentNumber", "date", "customer", "description", "total");

    @Autowired private ReportTemplateService templates;
    @Autowired private SessionContext session;

    @BeforeEach
    void signIn() {
        session.signIn(signedIn(1));
    }

    @AfterEach
    void tearDown() {
        session.clear();
    }

    @Test
    @DisplayName("The seeded system template applies when the user has none of their own")
    void systemDefaultApplies() {
        ReportTemplate effective = templates.effective(ReportTemplateKey.QUOTATION, 999_999);

        assertThat(effective.isSystemScope()).isTrue();
        assertThat(effective.getTemplateKey()).isEqualTo(ReportTemplateKey.QUOTATION);
        assertThat(effective.getPaperSize()).isEqualTo(PaperSize.A4);
        assertThat(templates.printedFields(effective)).isNotEmpty();
    }

    @Test
    @DisplayName("A saved copy becomes the user's own layout and carries its columns")
    void saveAsNewStoresColumns() {
        ReportTemplate created = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("My Quotation", PaperSize.A5, "Header", "Footer",
                        QUOTATION_FIELDS));

        assertThat(created.getTemplateScope()).isEqualTo(ReportTemplate.SCOPE_USER);
        assertThat(created.getOwnerUserId()).isEqualTo(1);
        assertThat(templates.printedFields(created)).containsExactlyElementsOf(QUOTATION_FIELDS);
        assertThat(templates.forType(ReportTemplateKey.QUOTATION, 1))
                .anyMatch(found -> found.getTemplateName().equals("My Quotation"));
    }

    @Test
    @DisplayName("E-1: a layout needs a name and at least one column")
    void requiresNameAndColumns() {
        assertThatThrownBy(() -> templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("", PaperSize.A4, null, null, QUOTATION_FIELDS)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TEMPLATE_INCOMPLETE);

        assertThatThrownBy(() -> templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("No columns", PaperSize.A4, null, null, List.of())))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TEMPLATE_INCOMPLETE);
    }

    @Test
    @DisplayName("E-2: a template name is unique per document or report type")
    void rejectsDuplicateName() {
        templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Repeated", PaperSize.A4, null, null, QUOTATION_FIELDS));

        assertThatThrownBy(() -> templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Repeated", PaperSize.A4, null, null, QUOTATION_FIELDS)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TEMPLATE_DUPLICATE);
    }

    @Test
    @DisplayName("The same name may be used for a different document type")
    void nameIsScopedToTheType() {
        templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Shared name", PaperSize.A4, null, null, QUOTATION_FIELDS));

        ReportTemplate other = templates.saveAsNew(ReportTemplateKey.CASH_SALE,
                new ReportTemplateService.Form("Shared name", PaperSize.A5, null, null,
                        List.of("documentNumber", "date", "customer", "total")));

        assertThat(other.getTemplateName()).isEqualTo("Shared name");
    }

    @Test
    @DisplayName("E-3: eight columns fit A5, nine do not")
    void columnLimitFollowsThePaperSize() {
        List<String> nineFields = List.of("documentNumber", "date", "customer", "attention",
                "description", "uom", "quantity", "unitPrice", "total");

        assertThatThrownBy(() -> templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Too wide", PaperSize.A5, null, null, nineFields)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TEMPLATE_DOES_NOT_FIT);

        // The same nine columns are fine on A4.
        ReportTemplate wide = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Wide enough", PaperSize.A4, null, null, nineFields));
        assertThat(templates.printedFields(wide)).hasSize(9);
    }

    @Test
    @DisplayName("The document number, customer and total cannot be removed")
    void requiredFieldsStay() {
        assertThatThrownBy(() -> templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Missing total", PaperSize.A4, null, null,
                        List.of("documentNumber", "customer", "description"))))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.TEMPLATE_INCOMPLETE);
    }

    @Test
    @DisplayName("A system layout cannot be edited; a copy must be saved instead")
    void systemLayoutIsReadOnly() {
        ReportTemplate system = templates.effective(ReportTemplateKey.QUOTATION, 1);

        assertThatThrownBy(() -> templates.save(system.getTemplateId(),
                new ReportTemplateService.Form("Renamed", PaperSize.A4, null, null, QUOTATION_FIELDS)))
                .isInstanceOf(CubsException.class);
    }

    @Test
    @DisplayName("Reset removes the user's own layouts so the system one applies again")
    void resetReturnsToTheSystemLayout() {
        templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Temporary", PaperSize.A5, null, null, QUOTATION_FIELDS));

        templates.resetToSystemDefault(ReportTemplateKey.QUOTATION, 1);

        assertThat(templates.forType(ReportTemplateKey.QUOTATION, 1))
                .noneMatch(found -> found.getTemplateName().equals("Temporary"));
        assertThat(templates.effective(ReportTemplateKey.QUOTATION, 1).isSystemScope()).isTrue();
    }

    @Test
    @DisplayName("Only an administrator may set the default layout")
    void onlyAdminSetsTheDefault() {
        ReportTemplate mine = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Mine", PaperSize.A4, null, null, QUOTATION_FIELDS));

        session.signIn(signedIn(7));
        assertThatThrownBy(() -> templates.setAsDefault(mine.getTemplateId()))
                .isInstanceOf(CubsException.class);

        session.signIn(signedIn(1));
        templates.setAsDefault(mine.getTemplateId());
        assertThat(templates.effective(ReportTemplateKey.QUOTATION, 1).getTemplateName()).isEqualTo("Mine");
    }

@Test
    @DisplayName("Grouping and sorting are stored and read back; an unset layout has none")
    void storesGroupingAndSorting() {
        ReportTemplate ordered = templates.saveAsNew(ReportTemplateKey.QUOTATION,
                new ReportTemplateService.Form("Ordered layout", PaperSize.A4, null, null,
                        QUOTATION_FIELDS, "customer", "date", false));

        ReportTemplateService.Order order = templates.orderOf(ordered);
        assertThat(order.groupField()).isEqualTo("customer");
        assertThat(order.sortField()).isEqualTo("date");
        assertThat(order.sortAscending()).isFalse();

        // A layout that never set them reads back as "no group, ascending".
        ReportTemplateService.Order untouched =
                templates.orderOf(templates.effective(ReportTemplateKey.CASH_SALE, 1));
        assertThat(untouched.groupField()).isNull();
        assertThat(untouched.sortField()).isNull();
        assertThat(untouched.sortAscending()).isTrue();
    }
    private SignedInUser signedIn(int userId) {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        return SignedInUser.of(userId, "user" + userId, "User " + userId,
                userId == 1 ? "ADMIN" : "USER", rights);
    }
}
