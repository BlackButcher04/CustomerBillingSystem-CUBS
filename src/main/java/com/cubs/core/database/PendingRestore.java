package com.cubs.core.database;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * A restore that has been prepared but not yet applied.
 *
 * <p>A restore cannot happen while the application is running: Firebird holds the database file
 * open, so replacing it underneath a live connection is refused. The restore is therefore written
 * to a staging file, a marker is left behind, and the swap happens at the next start, before any
 * connection exists.</p>
 *
 * <p>This is the same reason SQL Accounting puts backup and restore in a manager that runs before
 * login: at that moment nothing is attached.</p>
 */
public final class PendingRestore {

    /** One marker in the user's home; it survives the application exiting. */
    private static final Path MARKER = Path.of(System.getProperty("user.home"), ".cubs-restore-pending");

    private PendingRestore() {
    }

    /** Records that {@code staged} should replace {@code database} at the next start. */
    public static void record(Path database, Path staged) {
        try {
            Files.writeString(MARKER,
                    database.toAbsolutePath() + System.lineSeparator() + staged.toAbsolutePath(),
                    StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException("Could not record the pending restore.", failure);
        }
    }

    public static boolean exists() {
        return Files.exists(MARKER);
    }

    /**
     * Applies a recorded restore. Called at start-up before Spring opens a connection.
     *
     * @return a short description of what was done, or null when there was nothing to do
     */
    public static String applyIfPending() {
        if (!exists()) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(MARKER, StandardCharsets.UTF_8);
            if (lines.size() < 2) {
                Files.deleteIfExists(MARKER);
                return "A pending restore marker was unreadable and has been removed.";
            }

            Path database = Path.of(lines.get(0).trim());
            Path staged = Path.of(lines.get(1).trim());

            if (!Files.exists(staged)) {
                Files.deleteIfExists(MARKER);
                return "The staged restore file was missing, so nothing was replaced.";
            }

            // Keep what was there: a restore is destructive and the previous file is the only
            // way back if the backup turns out to be the wrong one.
            if (Files.exists(database)) {
                Path previous = database.resolveSibling(database.getFileName() + ".before-restore");
                Files.move(database, previous, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(staged, database, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(MARKER);

            return "The database was restored before start-up.";
        } catch (IOException failure) {
            return "The pending restore could not be applied: " + failure.getMessage();
        }
    }

    /** Removes a pending restore without applying it. */
    public static void discard() {
        try {
            Files.deleteIfExists(MARKER);
        } catch (IOException ignored) {
            // Nothing useful to do: the marker is advisory.
        }
    }

    /** Exposed for tests. */
    public static Path markerPath() {
        return MARKER;
    }
}
