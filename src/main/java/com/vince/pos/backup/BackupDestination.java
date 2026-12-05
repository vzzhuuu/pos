package com.vince.pos.backup;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

// Where finished backups are kept. Today that is a folder; a cloud or network destination later
// is one more class that implements this, and nothing that makes the backup has to change.
public interface BackupDestination {

    // Keep a finished dump under this name
    void store(Path dumpFile, String fileName) throws IOException;

    // Backups kept so far, newest first
    List<BackupFile> list();

    // Delete the older ones, keeping the newest `keep` (never fewer than one)
    void deleteAllButNewest(int keep);

    // Plain-words description for the screen, e.g. the folder path
    String location();
}
