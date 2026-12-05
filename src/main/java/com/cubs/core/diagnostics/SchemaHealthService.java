package com.cubs.core.diagnostics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Probes the database and reports what is actually there.
 *
 * <p>This exists for two reasons. It is the visible proof that JavaFX, Spring, Hibernate and
 * Firebird are genuinely wired together end to end, and it is the first thing to check when
 * a packaged build misbehaves on a customer machine, where there is no IDE and no console.</p>
 *
 * <p>{@link #check()} never throws: a desktop app with an unreachable database must still open
 * its window and explain itself rather than die during startup.</p>
 *
 * <h2>Two Firebird details worth knowing</h2>
 *
 * <p><strong>Identifier case.</strong> Every identifier in migration V1 is unquoted, so
 * Firebird folds it to uppercase. Flyway creates its own history table with <em>quoted
 * lowercase</em> identifiers, so the table is {@code "flyway_schema_history"} and its columns
 * are {@code "version"}, {@code "success"} and so on. An unquoted reference folds to
 * {@code FLYWAY_SCHEMA_HISTORY} and fails with "unknown name". This is the only place in the
 * schema where case matters.</p>
 *
 * <p><strong>Column types.</strong> Flyway declares {@code success} as {@code SMALLINT}
 * holding 0/1, not as a {@code BOOLEAN}, so comparing it to {@code TRUE} raises a conversion
 * error. Rather than fight the type in SQL, the rows are read and converted by the driver,
 * which keeps this working if a future Flyway version changes the declaration.</p>
 */
@Service
public class SchemaHealthService {

    private static final Logger log = LoggerFactory.getLogger(SchemaHealthService.class);

    private static final String SQL_ENGINE_VERSION =
            "SELECT rdb$get_context('SYSTEM','ENGINE_VERSION') FROM rdb$database";

    private static final String SQL_TABLE_COUNT =
            "SELECT COUNT(*) FROM rdb$relations "
                    + "WHERE rdb$system_flag = 0 AND rdb$view_blr IS NULL";

    private static final String SQL_MIGRATIONS =
            "SELECT \"version\", \"success\" FROM \"flyway_schema_history\" "
                    + "ORDER BY \"installed_rank\"";

    /** Headline counts. Table names are fixed constants, never caller-supplied. */
    private static final Map<String, String> HEADLINE_COUNTS = new LinkedHashMap<>();

    static {
        HEADLINE_COUNTS.put("Customers", "SELECT COUNT(*) FROM customer");
        HEADLINE_COUNTS.put("Quotations", "SELECT COUNT(*) FROM sales_document WHERE doc_type = 'QUOTATION'");
        HEADLINE_COUNTS.put("Cash Sales", "SELECT COUNT(*) FROM sales_document WHERE doc_type = 'CASH_SALE'");
        HEADLINE_COUNTS.put("Payments", "SELECT COUNT(*) FROM payment");
    }

    private final JdbcTemplate jdbc;

    public SchemaHealthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SchemaHealth check() {
        try {
            String engineVersion = jdbc.queryForObject(SQL_ENGINE_VERSION, String.class);
            Long tableCount = jdbc.queryForObject(SQL_TABLE_COUNT, Long.class);

            List<AppliedMigration> migrations = appliedMigrations();
            List<AppliedMigration> succeeded = migrations.stream()
                    .filter(AppliedMigration::success)
                    .toList();

            Map<String, Long> counts = new LinkedHashMap<>();
            HEADLINE_COUNTS.forEach((label, sql) -> counts.put(label, safeCount(sql)));

            return new SchemaHealth(
                    true,
                    engineVersion == null ? "unknown" : engineVersion.trim(),
                    tableCount == null ? 0 : tableCount.intValue(),
                    succeeded.isEmpty() ? null : "V" + succeeded.get(succeeded.size() - 1).version(),
                    succeeded.size(),
                    counts,
                    null);
        } catch (RuntimeException failure) {
            log.warn("Database probe failed: {}", failure.getMessage());
            return SchemaHealth.unreachable(failure.getMessage());
        }
    }

    private List<AppliedMigration> appliedMigrations() {
        return jdbc.query(SQL_MIGRATIONS,
                (resultSet, rowNumber) -> new AppliedMigration(
                        resultSet.getString(1),
                        resultSet.getBoolean(2)));
    }

    private long safeCount(String sql) {
        try {
            // COUNT(*) is BIGINT in Firebird, so it is read as Long and narrowed here rather
            // than asking the driver for an Integer it may refuse to produce.
            Long value = jdbc.queryForObject(sql, Long.class);
            return value == null ? 0L : value;
        } catch (RuntimeException missingTable) {
            // A partially migrated database should degrade the dashboard, not break it.
            return 0L;
        }
    }

    /** One row of Flyway's history, in installed order. */
    private record AppliedMigration(String version, boolean success) {
    }
}
