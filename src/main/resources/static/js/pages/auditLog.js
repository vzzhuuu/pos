let currentAuditData = [];

function prettyAuditAction(action) {
    const text = String(action || '').toLowerCase().replace(/_/g, ' ');
    return text.charAt(0).toUpperCase() + text.slice(1);
}

function auditActionChip(action) {
    const name = String(action || '');
    let cls = 'chip-info';
    if (/(REVERSED|DELETED|LOCKED)/.test(name)) cls = 'chip-danger';
    else if (/(OVERRIDE|CORRECTED|EDITED|RETURNED|ADJUSTED|CHANGED)/.test(name)) cls = 'chip-warning';
    return `<span class="chip ${cls}">${escapeHtml(prettyAuditAction(name))}</span>`;
}

async function renderAuditLog() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Audit Log</h1>
            <span class="spacer"></span>
            <select id="audit-action-filter" onchange="filterAuditTable()" style="margin:0;">
                <option value="">All actions</option>
            </select>
            <input type="text" id="audit-search" placeholder="Search user, record, reason or details..."
                   oninput="filterAuditTable()" style="width: 320px; margin: 0;"/>
            <button class="btn-secondary" onclick="renderAuditLog()">Refresh</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>When</th>
                    <th>User</th>
                    <th>Action</th>
                    <th>Record</th>
                    <th>Reason</th>
                    <th>Details</th>
                </tr>
            </thead>
            <tbody id="audit-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>
        <p class="muted" style="margin-top:8px;">Shows the 100 most recent entries. Entries can't be edited or deleted.</p>
    `;

    try {
        currentAuditData = await apiGet('/api/audit');
        const select = document.getElementById('audit-action-filter');
        if (!select) return;
        const actions = [...new Set(currentAuditData.map(a => a.action))].sort();
        select.innerHTML = `<option value="">All actions</option>` +
            actions.map(a => `<option value="${escapeHtml(a)}">${escapeHtml(prettyAuditAction(a))}</option>`).join('');
        filterAuditTable();
    } catch (error) {
        showError(error);
    }
}

function filterAuditTable() {
    const tbody = document.getElementById('audit-tbody');
    if (!tbody) return;
    const query = document.getElementById('audit-search').value.toLowerCase();
    const action = document.getElementById('audit-action-filter').value;

    const rows = currentAuditData.filter(a => {
        if (action && a.action !== action) return false;
        if (!query) return true;
        const haystack = [a.username, a.entityType, a.entityId, a.reason, a.details, prettyAuditAction(a.action)]
            .join(' ').toLowerCase();
        return haystack.includes(query);
    });

    if (rows.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6">No entries found</td></tr>`;
        return;
    }
    tbody.innerHTML = rows.map(a => `
        <tr>
            <td style="white-space:nowrap;">${escapeHtml(String(a.createdAt || '').slice(0, 16).replace('T', ' '))}</td>
            <td>${escapeHtml(a.username ?? '')}</td>
            <td>${auditActionChip(a.action)}</td>
            <td>${escapeHtml(a.entityType ?? '')}${a.entityId != null ? ' #' + a.entityId : ''}</td>
            <td>${escapeHtml(a.reason ?? '')}</td>
            <td title="${escapeHtml(a.details ?? '')}">${escapeHtml((a.details ?? '').length > 90 ? a.details.slice(0, 90) + '…' : (a.details ?? ''))}</td>
        </tr>
    `).join('');
}