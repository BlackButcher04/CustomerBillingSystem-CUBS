package com.cubs.core.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Creates an empty database on a new machine, so a customer PC needs nothing but Firebird itself.
 *
 * <p>A seed file is copied rather than a database being created through JDBC: the seed is UTF8 with
 * page size 8192, matching what the application has always used, whereas a server-side create takes
 * the server's default character set - usually {@code NONE} - and the difference only shows up months
 * later as unreadable text.</p>
 *
 * <p>Runs before Spring opens a connection. It never overwrites an existing file: a missing database
 * is a new machine, but an existing-but-unopenable database is a problem to report, not to replace.</p>
 */
public final class DatabaseBootstrap {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBootstrap.class);
    private static final String SEED = "/db/seed/CUBS-EMPTY.FDB";

    private DatabaseBootstrap() {
    }

    /**
     * Ensures the configured database exists when it can be created from here.
     *
     * @return one line describing what was done or why nothing was, ready for the log and the error
     *         window; {@code null} when the database was already in place
     */
    public static String ensureDatabase() {
        if ("false".equalsIgnoreCase(env("CUBS_DB_CREATE", "true"))) {
            return null;
        }
        String host = env("CUBS_DB_HOST", "localhost");
        String file = env("CUBS_DB_FILE", "C:/Data/CUBS/CUBS.FDB");

        Path target = Path.of(file.replace('\\', '/'));
        if (Files.exists(target)) {
            return null;
        }
        if (!isLocal(host)) {
            return "The database " + file + " does not exist. It is on " + host
                    + ", so it must be created there - this machine cannot write that disk.";
        }

        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (InputStream seed = DatabaseBootstrap.class.getResourceAsStream(SEED)) {
                if (seed == null) {
                    return "The database " + file + " does not exist and this build carries no seed to create it";
                }
                Files.copy(seed, target);
            }
            String outcome = "Created an empty database at " + target
                    + " (UTF8, page size 8192) because none existed";
            log.info(outcome);
            return outcome;
        } catch (Exception failure) {
            String outcome = "The database " + file + " does not exist and could not be created: "
                    + failure.getMessage();
            log.warn(outcome);
            return outcome;
        }
    }

    private static boolean isLocal(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
