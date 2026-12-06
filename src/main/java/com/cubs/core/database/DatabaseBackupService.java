package com.cubs.core.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Backup and restore with Firebird's own {@code gbak}.
 *
 * <p>Backup runs against the live database: {@code gbak} takes a consistent snapshot, so it is
 * safe while the application is in use.</p>
 *
 * <p>Restore cannot. It is staged as {@code <database>.pending} and applied at the next start by
 * {@link PendingRestore}, when no connection exists.</p>
 */
@Service
public class DatabaseBackupService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBackupService.class);

    /** gbak reports failure through its exit code; anything else means the command did not run. */
    private static final int TIMEOUT_MINUTES = 30;

    private final Path databaseFile;
    private final Path gbak;
    private final String username;
    private final String password;
    private final String datasourceUrl;

    public DatabaseBackupService(
            @Value("${cubs.database.file:C:/Data/CUBS/CUBS.FDB}") String databaseFile,
            @Value("${cubs.database.gbak:C:\\Program Files\\Firebird\\Firebird_5_0\\gbak.exe}") String gbak,
            @Value("${spring.datasource.username:SYSDBA}") String username,
            @Value("${spring.datasource.password:masterkey}") String password,
            @Value("${spring.datasource.url:jdbc:firebirdsql://localhost:3050/C:/Data/CUBS/CUBS.FDB}") String datasourceUrl) {
        this.databaseFile = Path.of(databaseFile);
        this.gbak = Path.of(gbak);
        this.username = username;
        this.password = password;
        this.datasourceUrl = datasourceUrl;
    }

    public Path databaseFile() {
        return databaseFile;
    }

    public Path gbakPath() {
        return gbak;
    }

    /** True when gbak is where the configuration says it is. */
    public boolean available() {
        return Files.isExecutable(gbak);
    }

    /** A human sentence for the screen, so a missing tool is visible rather than a mystery. */
    public String availabilityMessage() {
        if (available()) {
            return "Backups are taken with gbak, from " + gbak + ".";
        }
        return "gbak was not found at " + gbak
                + ". Set cubs.database.gbak to the Firebird bin folder and try again.";
    }

    public Path stagedRestoreFile() {
        return databaseFile.resolveSibling(databaseFile.getFileName() + ".pending");
    }

    // ------------------------------------------------------------------ backup

    /**
     * Writes a logical backup of the live database to {@code target}.
     *
     * @return the file written
     */
    public Path backup(Path target) throws IOException {
        requireAvailable();
        Files.createDirectories(target.toAbsolutePath().getParent());

        List<String> command = new ArrayList<>(List.of(
                gbak.toString(), "-b", "-v",
                "-user", username, "-password", password,
                databaseFile.toAbsolutePath().toString(),
                target.toAbsolutePath().toString()));

        run(command, "backup");

        if (!Files.exists(target) || Files.size(target) < 1024) {
            throw new IOException("gbak reported success but the backup file is missing or empty.");
        }
        log.info("Database backed up to {} ({} bytes)", target, Files.size(target));
        return target;
    }

    // ------------------------------------------------------------------ restore

    /**
     * Restores {@code backupFile} into the staging database and records the swap for the next
     * start. Nothing that is currently open is touched.
     *
     * @return the staging file, which becomes the database after a restart
     */
    public Path stageRestore(Path backupFile) throws IOException {
        requireAvailable();
        if (!Files.exists(backupFile)) {
            throw new IOException("The chosen backup file does not exist.");
        }

        Path staged = stagedRestoreFile();
        Files.deleteIfExists(staged);

        List<String> command = new ArrayList<>(List.of(
                gbak.toString(), "-c", "-v",
                "-user", username, "-password", password,
                backupFile.toAbsolutePath().toString(),
                staged.toAbsolutePath().toString()));

        run(command, "restore");

        if (!Files.exists(staged) || Files.size(staged) < 1024) {
            throw new IOException("gbak reported success but the restored database is missing or empty.");
        }

        // Prove the restored copy is a working CUBS database before anything is replaced.
        // A backup of the wrong database restores cleanly and would otherwise be swapped in.
        validateRestoredDatabase(staged);

        PendingRestore.record(databaseFile, staged);
        log.warn("A restore has been staged in {} and will be applied at the next start", staged);
        return staged;
    }

    // ------------------------------------------------------------------ plumbing

    private void requireAvailable() throws IOException {
        if (!available()) {
            throw new IOException("gbak was not found at " + gbak
                    + ". Set cubs.database.gbak to the Firebird bin folder.");
        }
    }

    private void run(List<String> command, String what) throws IOException {
        log.info("Running {}", String.join(" ", maskPassword(command)));

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();

        byte[] output = process.getInputStream().readAllBytes();
        String text = new String(output, StandardCharsets.UTF_8);

        try {
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IOException("The " + what + " did not finish within " + TIMEOUT_MINUTES + " minutes.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("The " + what + " was interrupted.", interrupted);
        }

        if (process.exitValue() != 0) {
            // gbak explains itself on stdout; surface the tail rather than a bare exit code.
            String tail = text.length() > 600 ? text.substring(text.length() - 600) : text;
            throw new IOException("gbak failed (" + what + ", exit " + process.exitValue() + "): " + tail.trim());
        }
    }

    /** Keeps the password out of the log while still showing the command shape. */
    private List<String> maskPassword(List<String> command) {
        List<String> masked = new ArrayList<>(command);
        for (int i = 0; i < masked.size() - 1; i++) {
            if ("-password".equals(masked.get(i))) {
                masked.set(i + 1, "****");
            }
        }
        return masked;
    }
    /**
     * Opens the restored copy and checks it is a CUBS database with somebody able to sign in.
     *
     * <p>gbak succeeding only means the file is a valid Firebird backup. It says nothing about
     * which database was backed up. Restoring a copy of the wrong system would replace this one
     * with something that starts and then fails, or worse, looks plausible and is not.</p>
     */
    private void validateRestoredDatabase(Path staged) throws IOException {
        String url = jdbcPrefix() + staged.toAbsolutePath().toString().replace('\\', '/');

        try (java.sql.Connection connection = java.sql.DriverManager.getConnection(url, username, password)) {
            java.util.Set<String> required = new java.util.LinkedHashSet<>(java.util.List.of(
                    "APP_USER", "CUSTOMER", "SALES_DOCUMENT", "DOCUMENT_LINE_ITEM", "PAYMENT", "REPORT_TEMPLATE"));

            java.util.Set<String> present = new java.util.LinkedHashSet<>();
            try (java.sql.PreparedStatement query = connection.prepareStatement(
                    "SELECT TRIM(rdb$relation_name) FROM rdb$relations WHERE rdb$relation_name IN "
                            + "('APP_USER','CUSTOMER','SALES_DOCUMENT','DOCUMENT_LINE_ITEM','PAYMENT','REPORT_TEMPLATE')");
                 java.sql.ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    present.add(rows.getString(1).trim());
                }
            }

            java.util.Set<String> missing = new java.util.LinkedHashSet<>(required);
            missing.removeAll(present);
            if (!missing.isEmpty()) {
                discard(staged);
                throw new IOException("That file is not a CUBS backup: it has no "
                        + String.join(", ", missing) + " table.");
            }

            // A restored database nobody can sign into is not a recovery.
            try (java.sql.Statement count = connection.createStatement();
                 java.sql.ResultSet users = count.executeQuery("SELECT COUNT(*) FROM app_user")) {
                int total = users.next() ? users.getInt(1) : 0;
                if (total == 0) {
                    discard(staged);
                    throw new IOException("That backup holds no user accounts, so nobody could sign in. "
                            + "Nothing was replaced.");
                }
            }
        } catch (java.sql.SQLException failure) {
            discard(staged);
            throw new IOException("The restored copy could not be opened, so it was discarded: "
                    + failure.getMessage(), failure);
        }
    }

    private void discard(Path staged) {
        try {
            Files.deleteIfExists(staged);
        } catch (IOException ignored) {
            // Nothing useful to do; the marker was never written.
        }
        PendingRestore.discard();
    }

    /** {@code jdbc:firebirdsql://host:port/} taken from the configured datasource URL. */
    private String jdbcPrefix() {
        int hostStart = datasourceUrl.indexOf("//");
        if (hostStart < 0) {
            return "jdbc:firebirdsql://localhost:3050/";
        }
        int pathStart = datasourceUrl.indexOf('/', hostStart + 2);
        return pathStart < 0 ? "jdbc:firebirdsql://localhost:3050/"
                : datasourceUrl.substring(0, pathStart + 1);
    }}
