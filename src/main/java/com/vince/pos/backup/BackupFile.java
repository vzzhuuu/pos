package com.vince.pos.backup;

import java.time.LocalDateTime;

public record BackupFile(String name, long sizeBytes, LocalDateTime takenAt) {}
