package com.cubs.core.database;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Backup and restore against the real Firebird tools.
 *
 * <p>The backup test actually runs gbak, because a backup that is merely attempted is worthless;
 * the point is the file that comes out. It skips rather than fails where Firebird is not
 * installed, so the suite still runs on a machine without it.</p>
 */
class DatabaseBackupTest {

    private static final String GBAK = "C:\\Program Files\\Firebird\\Firebird_5_0\\gbak.exe";
    private static final String TEST_DATABASE = "C:/Data/CUBS/CUBS_TEST.FDB";

    @AfterEach
    void clearMarker() {
        PendingRestore.discard();
    }

    @Test
    @DisplayName("gbak writes a real backup file of the live database")
    void backsUpTheLiveDatabase(@TempDir Path folder) throws Exception {
        DatabaseBackupService service = new DatabaseBackupService(
                TEST_DATABASE, GBAK, "SYSDBA", "masterkey");
        assumeTrue(service.available(), "gbak is not installed here");
        assumeTrue(Files.exists(Path.of(TEST_DATABASE)), "the test database is not present");

        Path backup = folder.resolve("test.fbk");
        service.backup(backup);

        assertThat(Files.exists(backup)).isTrue();
        assertThat(Files.size(backup))
                .as("a real backup of this schema is far larger than a kilobyte")
                .isGreaterThan(10_000);
    }

    @Test
    @DisplayName("A staged restore is swapped in at the next start and the old file is kept")
    void appliesAStagedRestore(@TempDir Path folder) throws Exception {
        Path database = folder.resolve("CUBS.FDB");
        Path staged = folder.resolve("CUBS.FDB.pending");
        Files.writeString(database, "the database as it was");
        Files.writeString(staged, "the database as restored");

        PendingRestore.record(database, staged);
        assertThat(PendingRestore.exists()).isTrue();

        String outcome = PendingRestore.applyIfPending();

        assertThat(outcome).contains("restored");
        assertThat(Files.readString(database)).isEqualTo("the database as restored");
        assertThat(Files.readString(folder.resolve("CUBS.FDB.before-restore")))
                .as("the replaced database is kept, because the backup may be the wrong one")
                .isEqualTo("the database as it was");
        assertThat(PendingRestore.exists()).isFalse();
        assertThat(Files.exists(staged)).isFalse();
    }

    @Test
    @DisplayName("A marker pointing at a missing file is discarded without touching the database")
    void missingStagedFileIsHarmless(@TempDir Path folder) throws Exception {
        Path database = folder.resolve("CUBS.FDB");
        Files.writeString(database, "untouched");

        PendingRestore.record(database, folder.resolve("gone.pending"));

        String outcome = PendingRestore.applyIfPending();

        assertThat(outcome).contains("missing");
        assertThat(Files.readString(database)).isEqualTo("untouched");
        assertThat(PendingRestore.exists()).isFalse();
    }
}
