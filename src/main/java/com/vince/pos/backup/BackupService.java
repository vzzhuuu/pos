package com.vince.pos.backup;

import com.vince.pos.backup.CommandRunner.CommandResult;
import com.vince.pos.shared.exception.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

// Makes a copy of the whole database with pg_dump, checks the copy can be read back, then hands it to
// the destination. Making the copy and choosing where it goes are separate on purpose.
@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);

    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;
    private final BackupProperties props;
    private final BackupDestination destination;
    private final CommandRunner runner;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile LocalDateTime lastFailureAt;
    private volatile String lastFailureMessage;

    public BackupService(@Value("${spring.datasource.url}") String jdbcUrl,
                         @Value("${spring.datasource.username:}") String dbUser,
                         @Value("${spring.datasource.password:}") String dbPassword,
                         BackupProperties props, BackupDestination destination, CommandRunner runner) {
        this.jdbcUrl = jdbcUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
        this.props = props;
        this.destination = destination;
        this.runner = runner;
    }

    // Runs one backup now. Throws a message the screen can show if it fails.
    public BackupFile runBackup() {
        if (!running.compareAndSet(false, true)) {
            throw new ValidationException("A backup is already running");
        }
        Path temp = null;
        try {
            temp = Files.createTempFile("pos-backup-", ".dump");
            return dumpVerifyAndStore(temp);
        } catch (ValidationException e) {
            recordFailure(e.getMessage());
            throw e;
        } catch (IOException e) {
            String message = "Backup failed: " + tidy(String.valueOf(e.getMessage()));
            recordFailure(message);
            throw new ValidationException(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            recordFailure("The backup was interrupted");
            throw new ValidationException("The backup was interrupted");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // a leftover temp file is harmless
                }
            }
            running.set(false);
        }
    }

    private BackupFile dumpVerifyAndStore(Path temp) throws IOException, InterruptedException {
        DbConnection db = DbConnection.parse(jdbcUrl);
        // The password goes in an environment variable, never on the command line (command lines can be listed)
        Map<String, String> environment = dbPassword.isBlank() ? Map.of() : Map.of("PGPASSWORD", dbPassword);
        Duration timeout = Duration.ofMinutes(props.getTimeoutMinutes());

        CommandResult dump = runner.run(dumpCommand(db, temp), environment, timeout);
        if (dump.exitCode() != 0) {
            throw new ValidationException("pg_dump failed: " + tidy(dump.output()));
        }
        if (Files.size(temp) == 0) {
            throw new ValidationException("pg_dump produced an empty file");
        }

        // A backup nobody can read is worse than none, so prove this one opens before keeping it
        CommandResult check = runner.run(List.of(tool("pg_restore"), "--list", temp.toString()), environment, timeout);
        if (check.exitCode() != 0 || check.output().isBlank()) {
            throw new ValidationException("The backup was made but could not be read back, so it was not kept: "
                    + tidy(check.output()));
        }

        String fileName = "pos-backup-" + LocalDateTime.now().format(FolderDestination.STAMP) + ".dump";
        destination.store(temp, fileName);
        destination.deleteAllButNewest(props.getKeep());
        lastFailureAt = null;
        lastFailureMessage = null;
        log.info("Backup saved: {}", fileName);
        return destination.list().stream()
                .filter(f -> f.name().equals(fileName))
                .findFirst()
                .orElseThrow(() -> new ValidationException("The backup was saved but could not be found afterwards"));
    }

    List<String> dumpCommand(DbConnection db, Path outputFile) {
        List<String> command = new ArrayList<>();
        command.add(tool("pg_dump"));
        command.add("--format=custom");
        command.add("--no-owner");
        command.add("--host=" + db.host());
        command.add("--port=" + db.port());
        if (!dbUser.isBlank()) command.add("--username=" + dbUser);
        command.add("--file=" + outputFile);
        command.add(db.database());
        return command;
    }

    // The program to run: from the configured Postgres folder, or just its name when it is on the PATH
    String tool(String name) {
        String folder = props.getPgBinFolder();
        if (folder == null || folder.isBlank()) return name;
        Path exe = Path.of(folder, name + ".exe");
        return Files.exists(exe) ? exe.toString() : Path.of(folder, name).toString();
    }

    public BackupStatus status() {
        List<BackupFile> files = destination.list();
        BackupFile latest = files.isEmpty() ? null : files.get(0);
        boolean stale = props.isEnabled()
                && (latest == null || latest.takenAt().isBefore(LocalDateTime.now().minusHours(props.getWarnAfterHours())));
        return new BackupStatus(props.isEnabled(), destination.location(), props.getKeep(), files.size(),
                latest == null ? null : latest.takenAt(),
                latest == null ? null : latest.name(),
                latest == null ? null : latest.sizeBytes(),
                stale, lastFailureAt, lastFailureMessage);
    }

    // True when the PC missed its nightly backup (it was switched off) and one is overdue
    public boolean needsCatchUp() {
        if (!props.isEnabled()) return false;
        List<BackupFile> files = destination.list();
        return files.isEmpty()
                || files.get(0).takenAt().isBefore(LocalDateTime.now().minusHours(props.getCatchUpAfterHours()));
    }

    private void recordFailure(String message) {
        lastFailureAt = LocalDateTime.now();
        lastFailureMessage = message;
        log.error("Backup failed: {}", message);
    }

    // Short enough for a screen, and never containing the database password
    private String tidy(String text) {
        String clean = text == null ? "" : text.trim();
        if (!dbPassword.isBlank()) clean = clean.replace(dbPassword, "***");
        if (clean.length() > 500) clean = "..." + clean.substring(clean.length() - 500);
        return clean;
    }
}
