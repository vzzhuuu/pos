package com.vince.pos.backup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Component
public class FolderDestination implements BackupDestination {

    private static final Logger log = LoggerFactory.getLogger(FolderDestination.class);

    static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
    // Only files named exactly like our backups are ever listed or deleted
    private static final Pattern NAME = Pattern.compile("pos-backup-(\\d{4}-\\d{2}-\\d{2}_\\d{6})\\.dump");

    private final BackupProperties props;

    public FolderDestination(BackupProperties props) {
        this.props = props;
    }

    private Path folder() {
        return Path.of(props.getFolder()).toAbsolutePath();
    }

    @Override
    public void store(Path dumpFile, String fileName) throws IOException {
        Files.createDirectories(folder());
        // Copy under a temporary name first, so a half-written file never looks like a backup
        Path partial = folder().resolve(fileName + ".partial");
        Files.copy(dumpFile, partial, StandardCopyOption.REPLACE_EXISTING);
        Files.move(partial, folder().resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public List<BackupFile> list() {
        Path folder = folder();
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files
                    .filter(Files::isRegularFile)
                    .map(this::toBackupFile)
                    .filter(java.util.Objects::nonNull)
                    .sorted(Comparator.comparing(BackupFile::takenAt).reversed())
                    .toList();
        } catch (IOException e) {
            log.warn("Could not read the backup folder {}: {}", folder, e.getMessage());
            return List.of();
        }
    }

    private BackupFile toBackupFile(Path path) {
        Matcher m = NAME.matcher(path.getFileName().toString());
        if (!m.matches()) return null;
        try {
            return new BackupFile(path.getFileName().toString(), Files.size(path),
                    LocalDateTime.parse(m.group(1), STAMP));
        } catch (DateTimeParseException | IOException e) {
            return null;
        }
    }

    @Override
    public void deleteAllButNewest(int keep) {
        for (BackupFile old : list().stream().skip(Math.max(keep, 1)).toList()) {
            try {
                Files.deleteIfExists(folder().resolve(old.name()));
            } catch (IOException e) {
                log.warn("Could not delete the old backup {}: {}", old.name(), e.getMessage());
            }
        }
    }

    @Override
    public String location() {
        return folder().toString();
    }
}
