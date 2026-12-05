// Backups: a warning chip in the header for people who manage settings, and the Backups section
// at the bottom of the Settings page.

function plural(count, word) {
    return count + ' ' + word + (count === 1 ? '' : 's');
}

// "just now", "5 minutes ago", "3 hours ago", "4 days ago"
function timeAgo(date, now = new Date()) {
    const minutes = Math.floor((now - date) / 60000);
    if (minutes < 1) return 'just now';
    if (minutes < 60) return plural(minutes, 'minute') + ' ago';
    const hours = Math.floor(minutes / 60);
    if (hours < 48) return plural(hours, 'hour') + ' ago';
    return plural(Math.floor(hours / 24), 'day') + ' ago';
}

function formatBytes(bytes) {
    if (bytes === null || bytes === undefined) return '';
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return Math.round(bytes / 1024) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
}

function formatBackupTime(date) {
    return date.toLocaleString('en-AU', {
        day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit'
    });
}

// What the header chip says, or '' when everything is fine (or backups are switched off on purpose)
function backupWarningText(status) {
    if (!status || !status.enabled) return '';
    if (status.lastBackupAt === null || status.lastBackupAt === undefined) {
        return status.lastFailureMessage ? 'Last backup failed' : 'No backup yet';
    }
    if (status.lastFailureMessage) return 'Last backup failed';
    if (status.stale) return 'Backup overdue';
    return '';
}

let backupStatusTimer = null;

async function refreshBackupWarning() {
    const chip = document.getElementById('backup-warning');
    if (!chip) return null;
    if (!can('MANAGE_SETTINGS')) {
        chip.style.display = 'none';
        return null;
    }
    try {
        const status = await request('GET', '/api/backup/status', undefined, { skipSessionExpired: true });
        const text = backupWarningText(status);
        chip.textContent = text ? '⚠ ' + text : '';
        chip.style.display = text ? '' : 'none';
        return status;
    } catch (error) {
        return null;   // a warning that can't load isn't worth interrupting anyone for
    }
}

// Check now, then every 10 minutes while the app stays open
function startBackupWarning() {
    refreshBackupWarning();
    if (!backupStatusTimer) {
        backupStatusTimer = setInterval(refreshBackupWarning, 10 * 60 * 1000);
    }
}

function backupBanners(status) {
    const banners = [];
    const when = status.lastBackupAt ? new Date(status.lastBackupAt) : null;
    if (!status.enabled) {
        banners.push('<div class="banner banner-warning">Automatic backups are switched off on this computer.</div>');
    } else if (!when) {
        banners.push('<div class="banner banner-danger">No backup has been made yet. Press "Back up now".</div>');
    } else if (status.stale) {
        banners.push(`<div class="banner banner-danger">The last backup was ${escapeHtml(timeAgo(when))}
            (${escapeHtml(formatBackupTime(when))}). Backups should happen every day.</div>`);
    } else {
        banners.push(`<div class="banner banner-info">Last backup: ${escapeHtml(formatBackupTime(when))}
            (${escapeHtml(timeAgo(when))}), ${escapeHtml(formatBytes(status.lastBackupSizeBytes))}.</div>`);
    }
    if (status.lastFailureMessage) {
        const failedAt = status.lastFailureAt ? ' at ' + formatBackupTime(new Date(status.lastFailureAt)) : '';
        banners.push(`<div class="banner banner-danger">The most recent attempt failed${escapeHtml(failedAt)}:
            ${escapeHtml(status.lastFailureMessage)}</div>`);
    }
    return banners.join('');
}

async function renderBackupSection() {
    const box = document.getElementById('backup-section');
    if (!box) return;
    box.innerHTML = '<h2>Backups</h2><p class="muted">Loading...</p>';
    let status;
    try {
        status = await apiGet('/api/backup/status');
    } catch (error) {
        box.innerHTML = '<h2>Backups</h2><div class="banner banner-warning">Could not load the backup status.</div>';
        showError(error);
        return;
    }
    if (document.getElementById('backup-section') !== box) return;   // they moved to another page meanwhile

    box.innerHTML = `
        <h2>Backups</h2>
        ${backupBanners(status)}
        <p class="muted" style="margin:8px 0;">
            Saved in: <strong>${escapeHtml(status.location)}</strong><br/>
            The newest ${escapeHtml(String(status.keep))} backups are kept (${escapeHtml(String(status.backupCount))} so far).
        </p>
        <button id="backup-now-btn" type="button" onclick="backupNow()">Back up now</button>
        <p class="muted" style="margin-top:12px;">
            Press this before switching the computer off. A backup only protects you if a copy also lives
            somewhere other than this computer, so keep that folder on a USB drive or a cloud-synced folder,
            or copy it there regularly.
        </p>
    `;
}

let backupInFlight = false;

async function backupNow() {
    if (backupInFlight) return;
    backupInFlight = true;
    const button = document.getElementById('backup-now-btn');
    if (button) {
        button.disabled = true;
        button.textContent = 'Backing up...';
    }
    try {
        await apiPost('/api/backup/run', {});
        toast('Backup saved');
    } catch (error) {
        showError(error);
    } finally {
        backupInFlight = false;
        await renderBackupSection();
        refreshBackupWarning();
    }
}