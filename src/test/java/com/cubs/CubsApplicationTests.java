package com.cubs;

import com.cubs.core.diagnostics.SchemaHealth;
import com.cubs.core.diagnostics.SchemaHealthService;
import com.cubs.core.security.ModuleCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * M0 acceptance: the Spring container starts against the real Firebird schema, and the
 * schema it finds is the one this build was written for.
 *
 * <p>These assertions are deliberately concrete — a table count, a migration version, the
 * module codes written by V2 — so that a drifted database fails the build instead of the
 * application surfacing it as an empty screen later.</p>
 */
@SpringBootTest
class CubsApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private SchemaHealthService schemaHealthService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Spring context starts")
    void contextLoads() {
        assertThat(context).isNotNull();
        assertThat(context.getBean(SchemaHealthService.class)).isNotNull();
    }

    @Test
    @DisplayName("Firebird is reachable and reports an engine version")
    void databaseIsReachable() {
        SchemaHealth health = schemaHealthService.check();

        assertThat(health.reachable())
                .as("database probe detail: %s", health.detail())
                .isTrue();
        assertThat(health.engineVersion()).startsWith("5.");
    }

    @Test
    @DisplayName("The full schema from migration V1 is present")
    void schemaHasEveryTable() {
        SchemaHealth health = schemaHealthService.check();

        List<String> tables = jdbc.queryForList(
                "SELECT TRIM(rdb$relation_name) FROM rdb$relations "
                        + "WHERE rdb$system_flag = 0 AND rdb$view_blr IS NULL",
                String.class);

        assertThat(tables)
                .as("every table created by V1")
                .contains(
                        "APP_USER", "ROLE_ACCESS_CONTROL", "USER_ACCESS_CONTROL", "AUDIT_TRAIL",
                        "CUSTOMER", "COMPANY_PROFILE",
                        "DOCUMENT_NUMBER_SETTING", "DOCUMENT_NUMBER_REGISTRY",
                        "SALES_DOCUMENT", "QUOTATION", "CASH_SALE", "DOCUMENT_LINE_ITEM",
                        "QUOTATION_TRANSFER", "QUOTATION_TRANSFER_ITEM",
                        "PAYMENT_TYPE", "PAYMENT", "PAYMENT_KNOCKOFF",
                        "REPORT_TEMPLATE", "REPORT_TEMPLATE_COLUMN",
                        "REPORT_TEMPLATE_GROUPING", "REPORT_TEMPLATE_FILTER",
                        "DOCUMENT_PRINT_SNAPSHOT");

        assertThat(health.tableCount()).isGreaterThanOrEqualTo(22);
        assertThat(health.schemaReady()).isTrue();
    }

    @Test
    @DisplayName("Both migrations are recorded as applied")
    void migrationsApplied() {
        // Flyway stores its table and columns as quoted lowercase identifiers, and declares
        // "success" as SMALLINT (0/1) rather than BOOLEAN.
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM \"flyway_schema_history\"", Integer.class);
        Integer succeeded = jdbc.queryForObject(
                "SELECT COUNT(*) FROM \"flyway_schema_history\" WHERE \"success\" = 1",
                Integer.class);

        assertThat(total).isGreaterThanOrEqualTo(2);
        assertThat(succeeded)
                .as("every recorded migration must have succeeded")
                .isEqualTo(total);
    }

    @Test
    @DisplayName("Migration V2 seeded a right for every module the sidebar offers")
    void everyModuleCodeIsSeeded() {
        List<String> seeded = jdbc.queryForList(
                "SELECT DISTINCT TRIM(module_code) FROM role_access_control", String.class);

        assertThat(Arrays.stream(ModuleCode.values()).map(ModuleCode::code).toList())
                .as("module codes declared in ModuleCode but missing from V2 seed")
                .allMatch(seeded::contains);
    }

    @Test
    @DisplayName("Module codes match the schema exactly (no drift in either direction)")
    void moduleCodesAndSeedDoNotDrift() {
        List<String> seeded = jdbc.queryForList(
                "SELECT DISTINCT TRIM(module_code) FROM role_access_control", String.class);

        List<String> declared = Arrays.stream(ModuleCode.values()).map(ModuleCode::code).toList();

        assertThat(seeded)
                .as("seeded module codes")
                .containsExactlyInAnyOrderElementsOf(declared);
    }
}
