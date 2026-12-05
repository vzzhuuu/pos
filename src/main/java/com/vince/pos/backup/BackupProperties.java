package com.vince.pos.backup;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

// Settings under "pos.backup." in application.properties
@Component
@ConfigurationProperties(prefix = "pos.backup")
public class BackupProperties {

    private boolean enabled = true;
    private String folder = "backups";
    private int keep = 30;
    // Folder that holds pg_dump and pg_restore. Blank means they are on the PATH
    private String pgBinFolder = "";
    // Warn admins when the newest backup is older than this
    private int warnAfterHours = 48;
    // Make up a missed nightly backup (PC was off) when the newest one is older than this
    private int catchUpAfterHours = 26;
    private int timeoutMinutes = 10;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getFolder() { return folder; }
    public void setFolder(String folder) { this.folder = folder; }
    public int getKeep() { return keep; }
    public void setKeep(int keep) { this.keep = keep; }
    public String getPgBinFolder() { return pgBinFolder; }
    public void setPgBinFolder(String pgBinFolder) { this.pgBinFolder = pgBinFolder; }
    public int getWarnAfterHours() { return warnAfterHours; }
    public void setWarnAfterHours(int warnAfterHours) { this.warnAfterHours = warnAfterHours; }
    public int getCatchUpAfterHours() { return catchUpAfterHours; }
    public void setCatchUpAfterHours(int catchUpAfterHours) { this.catchUpAfterHours = catchUpAfterHours; }
    public int getTimeoutMinutes() { return timeoutMinutes; }
    public void setTimeoutMinutes(int timeoutMinutes) { this.timeoutMinutes = timeoutMinutes; }
}
