package com.vince.pos.backup;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/backup")
public class BackupController {

    private final BackupService backupService;

    public BackupController(BackupService backupService) {
        this.backupService = backupService;
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
    public BackupStatus status() {
        return backupService.status();
    }

    @PostMapping("/run")
    @PreAuthorize("hasAuthority('MANAGE_SETTINGS')")
    public BackupFile run() {
        return backupService.runBackup();
    }
}
