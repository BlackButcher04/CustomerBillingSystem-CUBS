package com.cubs.service;

import com.cubs.repository.AppUserRepository;
import com.cubs.ui.AppInfo;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Small read-only health check used by the foundation screen. It verifies the
 * three moving parts of the desktop application: JavaFX, Spring and Firebird.
 */
@Service
public class SystemCheckService {

    private final JdbcTemplate jdbc;
    private final AppUserRepository users;
    private final Flyway flyway;

    public SystemCheckService(JdbcTemplate jdbc, AppUserRepository users, Flyway flyway) {
        this.jdbc = jdbc;
        this.users = users;
        this.flyway = flyway;
    }

    public SystemStatus run() {
        List<CheckItem> checks = new ArrayList<>();

        String firebirdVersion = null;
        try {
            firebirdVersion = jdbc.queryForObject(
                    "SELECT RDB$GET_CONTEXT('SYSTEM','ENGINE_VERSION') FROM RDB$DATABASE",
                    String.class);
            checks.add(new CheckItem("Firebird connection", "v" + firebirdVersion, true));
        } catch (Exception ex) {
            checks.add(new CheckItem("Firebird connection", friendly(ex), false));
        }

        int migrations = 0;
        try {
            migrations = flyway.info().applied().length;
            checks.add(new CheckItem("Flyway migrations", migrations + " applied", migrations >= 2));
        } catch (Exception ex) {
            checks.add(new CheckItem("Flyway migrations", friendly(ex), false));
        }

        long tables = 0;
        try {
            Long value = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM RDB$RELATIONS "
                            + "WHERE RDB$SYSTEM_FLAG = 0 AND RDB$VIEW_BLR IS NULL",
                    Long.class);
            tables = value == null ? 0 : value;
            checks.add(new CheckItem("Schema objects", tables + " tables", tables >= 20));
        } catch (Exception ex) {
            checks.add(new CheckItem("Schema objects", friendly(ex), false));
        }

        long userCount = 0;
        try {
            userCount = users.count();
            checks.add(new CheckItem("Seed data", userCount + " user account(s)", userCount >= 1));
        } catch (Exception ex) {
            checks.add(new CheckItem("Seed data", friendly(ex), false));
        }

        return new SystemStatus(
                System.getProperty("java.version", "21"),
                AppInfo.JAVAFX_VERSION,
                firebirdVersion == null ? "unavailable" : firebirdVersion,
                migrations,
                tables,
                userCount,
                List.copyOf(checks));
    }

    private String friendly(Exception ex) {
        Throwable root = ex;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.isBlank()) {
            return root.getClass().getSimpleName();
        }
        return message.length() > 120 ? message.substring(0, 117) + "..." : message;
    }
}
