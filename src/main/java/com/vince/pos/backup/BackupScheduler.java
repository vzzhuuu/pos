package com.vince.pos.backup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class BackupScheduler {

    private static final Logger log = LoggerFactory.getLogger(BackupScheduler.class);

    private final BackupService backupService;
    private final BackupProperties props;

    public BackupScheduler(BackupService backupService, BackupProperties props) {
        this.backupService = backupService;
        this.props = props;
    }

    // Every night at 2 a.m. (the PC's local time)
    @Scheduled(cron = "${pos.backup.cron:0 0 2 * * *}")
    public void nightly() {
        runQuietly("nightly");
    }

    // The shop PC may be switched off at 2 a.m., so shortly after start-up and then every hour
    // make up a backup that was missed
    @Scheduled(initialDelay = 2, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    public void catchUp() {
        if (backupService.needsCatchUp()) {
            runQuietly("catch-up");
        }
    }

    private void runQuietly(String why) {
        if (!props.isEnabled()) return;
        try {
            backupService.runBackup();
        } catch (RuntimeException e) {
            // already recorded as the last failure; the screen shows it
            log.warn("Scheduled backup ({}) did not complete: {}", why, e.getMessage());
        }
    }
}
