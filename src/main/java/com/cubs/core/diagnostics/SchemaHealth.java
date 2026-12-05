package com.cubs.core.diagnostics;

import java.util.Map;

/**
 * Result of probing the connected Firebird database.
 *
 * @param reachable       whether a connection could be opened at all
 * @param engineVersion   Firebird engine version reported by {@code rdb$get_context}
 * @param tableCount      number of user tables (system flag 0, not a view)
 * @param latestMigration highest successfully applied Flyway version, or {@code null}
 * @param migrationCount  number of applied Flyway migrations
 * @param counts          headline row counts shown on the dashboard
 * @param detail          human-readable failure reason when {@code reachable} is false
 */
public record SchemaHealth(
        boolean reachable,
        String engineVersion,
        int tableCount,
        String latestMigration,
        int migrationCount,
        Map<String, Long> counts,
        String detail) {

    public static SchemaHealth unreachable(String detail) {
        return new SchemaHealth(false, "unavailable", 0, null, 0, Map.of(), detail);
    }

    /** True when the schema this build expects is actually present. */
    public boolean schemaReady() {
        return reachable && tableCount >= 20 && latestMigration != null;
    }
}
