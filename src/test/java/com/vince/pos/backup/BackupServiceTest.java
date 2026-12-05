package com.vince.pos.backup;

import com.vince.pos.backup.CommandRunner.CommandResult;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Uses a fake pg_dump, so it needs no PostgreSQL tools, and a real temporary folder
class BackupServiceTest {

    @TempDir Path folder;

    private FakeRunner runner;
    private BackupProperties props;

    // Pretends to be pg_dump and pg_restore
    static class FakeRunner implements CommandRunner {
        final List<List<String>> commands = new ArrayList<>();
        final List<Map<String, String>> environments = new ArrayList<>();
        int dumpExit = 0;
        String dumpOutput = "";
        byte[] dumpBytes = "PGDMP fake".getBytes();
        int listExit = 0;
        String listOutput = "; Archive created";
        Runnable duringDump;

        @Override
        public CommandResult run(List<String> command, Map<String, String> environment, Duration timeout)
                throws IOException {
            commands.add(command);
            environments.add(environment);
            if (Path.of(command.get(0)).getFileName().toString().startsWith("pg_dump")) {
                if (duringDump != null) duringDump.run();
                for (String part : command) {
                    if (part.startsWith("--file=")) Files.write(Path.of(part.substring(7)), dumpBytes);
                }
                return new CommandResult(dumpExit, dumpOutput);
            }
            return new CommandResult(listExit, listOutput);
        }
    }

    @BeforeEach
    void setUp() {
        runner = new FakeRunner();
        props = new BackupProperties();
        props.setFolder(folder.toString());
    }

    private BackupService service(String password) {
        return new BackupService("jdbc:postgresql://dbhost:5544/pos", "posuser", password,
                props, new FolderDestination(props), runner);
    }

    private void oldBackup(LocalDateTime takenAt) throws IOException {
        Files.write(folder.resolve("pos-backup-" + takenAt.format(FolderDestination.STAMP) + ".dump"), new byte[]{1});
    }

    private long filesInFolder() throws IOException {
        try (var files = Files.list(folder)) {
            return files.count();
        }
    }

    @Test
    void aBackupIsSavedUnderATimestampedNameAndShowsInTheStatus() {
        BackupService service = service("pw");

        BackupFile saved = service.runBackup();

        assertThat(saved.name()).matches("pos-backup-\\d{4}-\\d{2}-\\d{2}_\\d{6}\\.dump");
        assertThat(Files.exists(folder.resolve(saved.name()))).isTrue();
        BackupStatus status = service.status();
        assertThat(status.lastBackupFile()).isEqualTo(saved.name());
        assertThat(status.stale()).isFalse();
        assertThat(status.lastFailureMessage()).isNull();
    }

    @Test
    void theDumpCommandUsesTheDatabaseFromTheUrlAndKeepsThePasswordOffTheCommandLine() {
        service("s3cret").runBackup();

        List<String> dump = runner.commands.get(0);
        assertThat(dump).contains("--host=dbhost", "--port=5544", "--username=posuser", "--format=custom");
        assertThat(dump.get(dump.size() - 1)).isEqualTo("pos");
        assertThat(dump).noneMatch(part -> part.contains("s3cret"));
        assertThat(runner.environments.get(0)).containsEntry("PGPASSWORD", "s3cret");
    }

    @Test
    void aBlankPasswordSetsNoEnvironmentVariable() {
        service("").runBackup();

        assertThat(runner.environments.get(0)).isEmpty();
    }

    @Test
    void theBackupIsReadBackBeforeItIsKept() {
        service("pw").runBackup();

        assertThat(runner.commands.get(1)).contains("--list");
    }

    @Test
    void aFailedDumpStoresNothingShowsTheReasonAndNeverRevealsThePassword() throws IOException {
        runner.dumpExit = 1;
        runner.dumpOutput = "FATAL: password authentication failed, password was s3cret";
        BackupService service = service("s3cret");

        assertThatThrownBy(service::runBackup)
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("pg_dump failed")
                .hasMessageNotContaining("s3cret");

        assertThat(filesInFolder()).isZero();
        assertThat(service.status().lastFailureMessage()).contains("pg_dump failed").doesNotContain("s3cret");
        assertThat(service.status().lastFailureAt()).isNotNull();
    }

    @Test
    void anEmptyDumpIsRefused() throws IOException {
        runner.dumpBytes = new byte[0];

        assertThatThrownBy(() -> service("pw").runBackup())
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("empty");
        assertThat(filesInFolder()).isZero();
    }

    @Test
    void aDumpThatCannotBeReadBackIsNotKept() throws IOException {
        runner.listExit = 1;
        runner.listOutput = "not a valid archive";

        assertThatThrownBy(() -> service("pw").runBackup())
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not kept");
        assertThat(filesInFolder()).isZero();
    }

    @Test
    void aSuccessfulBackupClearsTheLastFailure() {
        BackupService service = service("pw");
        runner.dumpExit = 1;
        assertThatThrownBy(service::runBackup).isInstanceOf(ValidationException.class);
        assertThat(service.status().lastFailureMessage()).isNotNull();

        runner.dumpExit = 0;
        service.runBackup();

        assertThat(service.status().lastFailureMessage()).isNull();
    }

    @Test
    void aMissingPgDumpGivesAReadableFailure() {
        CommandRunner broken = (command, environment, timeout) -> {
            throw new IOException("Cannot run program \"pg_dump\"");
        };
        BackupService service = new BackupService("jdbc:postgresql://h/db", "u", "pw", props,
                new FolderDestination(props), broken);

        assertThatThrownBy(service::runBackup)
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("Backup failed:");
    }

    @Test
    void oldBackupsAreDeletedButOnlyOurOwnFilesAndNeverTheLastOne() throws IOException {
        LocalDateTime now = LocalDateTime.now();
        for (int days = 1; days <= 5; days++) oldBackup(now.minusDays(days));
        Files.write(folder.resolve("notes.txt"), new byte[]{1});
        Files.write(folder.resolve("pos-backup-2020-01-01_000000.dump.partial"), new byte[]{1});
        props.setKeep(3);

        service("pw").runBackup();

        List<BackupFile> kept = new FolderDestination(props).list();
        assertThat(kept).hasSize(3);
        assertThat(kept.get(1).takenAt().toLocalDate()).isEqualTo(now.minusDays(1).toLocalDate());
        assertThat(kept.get(2).takenAt().toLocalDate()).isEqualTo(now.minusDays(2).toLocalDate());
        assertThat(Files.exists(folder.resolve("notes.txt"))).isTrue();
        assertThat(Files.exists(folder.resolve("pos-backup-2020-01-01_000000.dump.partial"))).isTrue();

        new FolderDestination(props).deleteAllButNewest(0);
        assertThat(new FolderDestination(props).list()).hasSize(1);
    }

    @Test
    void aSecondBackupIsRefusedWhileOneIsRunning() {
        BackupService service = service("pw");
        String[] refusal = new String[1];
        runner.duringDump = () -> {
            try {
                service.runBackup();
            } catch (ValidationException e) {
                refusal[0] = e.getMessage();
            }
        };

        service.runBackup();

        assertThat(refusal[0]).isEqualTo("A backup is already running");
        runner.duringDump = null;
        service.runBackup();   // and it can run again afterwards
    }

    @Test
    void noBackupAtAllCountsAsOutOfDateAndOverdue() {
        BackupService service = service("pw");

        assertThat(service.status().stale()).isTrue();
        assertThat(service.status().lastBackupAt()).isNull();
        assertThat(service.needsCatchUp()).isTrue();
    }

    @Test
    void aBackupOlderThanTheWarningTimeIsStale() throws IOException {
        oldBackup(LocalDateTime.now().minusHours(60));

        assertThat(service("pw").status().stale()).isTrue();
    }

    @Test
    void aRecentBackupIsNeitherStaleNorOverdue() throws IOException {
        oldBackup(LocalDateTime.now().minusHours(10));
        BackupService service = service("pw");

        assertThat(service.status().stale()).isFalse();
        assertThat(service.needsCatchUp()).isFalse();
    }

    @Test
    void aBackupAJustOverADayOldIsCaughtUpBeforeAnyoneIsWarned() throws IOException {
        oldBackup(LocalDateTime.now().minusHours(30));
        BackupService service = service("pw");

        assertThat(service.status().stale()).isFalse();
        assertThat(service.needsCatchUp()).isTrue();
    }

    @Test
    void whenBackupsAreSwitchedOffNothingIsStaleOrOverdue() {
        props.setEnabled(false);
        BackupService service = service("pw");

        assertThat(service.status().stale()).isFalse();
        assertThat(service.needsCatchUp()).isFalse();
    }

    @Test
    void filesThatAreNotOurBackupsAreIgnoredWhenListing() throws IOException {
        Files.write(folder.resolve("pos-backup-2026-13-45_999999.dump"), new byte[]{1});   // impossible date
        Files.write(folder.resolve("other.dump"), new byte[]{1});

        assertThat(new FolderDestination(props).list()).isEmpty();
    }

    @Test
    void theDatabaseAddressIsReadFromTheJdbcUrl() {
        assertThat(DbConnection.parse("jdbc:postgresql://localhost:5432/pos"))
                .isEqualTo(new DbConnection("localhost", 5432, "pos"));
        assertThat(DbConnection.parse("jdbc:postgresql://db.local/pos?sslmode=require"))
                .isEqualTo(new DbConnection("db.local", 5432, "pos"));
        assertThatThrownBy(() -> DbConnection.parse("jdbc:mysql://x/y")).isInstanceOf(ValidationException.class);
    }

    @Test
    void thePostgresToolsComeFromTheConfiguredFolderOrThePath() {
        assertThat(service("pw").tool("pg_dump")).isEqualTo("pg_dump");

        props.setPgBinFolder("/opt/pg/bin");
        assertThat(service("pw").tool("pg_dump")).endsWith("pg_dump");
        assertThat(service("pw").tool("pg_dump")).contains("bin");
    }
}
