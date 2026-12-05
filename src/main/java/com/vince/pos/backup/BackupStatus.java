package com.vince.pos.backup;

import java.time.LocalDateTime;

// What the Settings page and the warning banner need to know
public record BackupStatus(
        boolean enabled,
        String location,
        int keep,
        int backupCount,
        LocalDateTime lastBackupAt,
        String lastBackupFile,
        Long lastBackupSizeBytes,
        boolean stale,
        LocalDateTime lastFailureAt,
        String lastFailureMessage) {}
