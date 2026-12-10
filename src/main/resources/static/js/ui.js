// ui.js - shared UI helpers: toasts, dialogs, form dialogs, PIN approval.
// Loaded before api.js. Replaces alert() / confirm() / prompt().

// Escape text before putting it inside HTML (stops names like <b>x</b> becoming markup).
function escapeHtml(value) {
    return String(value ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

// ---------- Toasts ----------

function toast(message, type = 'success', durationMs = 3500) {
    let container = document.getElementById('toast-container');
    if (!container) {
        container = document.createElement('div');
        container.id = 'toast-container';
        document.body.appendChild(container);
    }
    const el = document.createElement('div');
    el.className = 'toast toast-' + type;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => el.remove(), type === 'error' ? Math.max(durationMs, 5000) : durationMs);
}

// Shows an error from a failed request. Cancelled dialogs and expired sessions are silent
// (the session case already sent the user back to the login screen).
function showError(error) {
    if (error && (error.code === 'CANCELLED' || error.code === 'NOT_SIGNED_IN')) return;
    toast((error && error.message) || 'Something went wrong', 'error');
}

// ---------- Modal base ----------

// Opens a modal and returns { box, close }. Escape closes it (calls onCancel).
function openModal({ title, bodyHtml, danger = false, onCancel = null }) {
    const overlay = document.createElement('div');
    overlay.className = 'modal-overlay';
    overlay.innerHTML = `
        <div class="modal${danger ? ' modal-danger' : ''}" role="dialog" aria-modal="true">
            <div class="modal-header"><h3>${escapeHtml(title)}</h3></div>
            <div class="modal-body">${bodyHtml}</div>
        </div>`;
    document.body.appendChild(overlay);

    function close() {
        document.removeEventListener('keydown', onKey);
        overlay.remove();
    }
    function onKey(event) {
        if (event.key === 'Escape') {
            close();
            if (onCancel) onCancel();
        }
    }
    document.addEventListener('keydown', onKey);

    return { box: overlay.querySelector('.modal'), close };
}

// ---------- Confirm ----------

// await confirmDialog({ title, message, confirmText, danger }) -> true / false
function confirmDialog({ title = 'Are you sure?', message = '', confirmText = 'Confirm', danger = false } = {}) {
    return new Promise(resolve => {
        const modal = openModal({
            title,
            danger,
            bodyHtml: `
                <p>${escapeHtml(message)}</p>
                <div class="modal-actions">
                    <button type="button" class="btn-secondary" data-act="cancel">Cancel</button>
                    <button type="button" class="${danger ? 'btn-danger' : ''}" data-act="ok">${escapeHtml(confirmText)}</button>
                </div>`,
            onCancel: () => resolve(false)
        });
        modal.box.querySelector('[data-act="cancel"]').onclick = () => { modal.close(); resolve(false); };
        const ok = modal.box.querySelector('[data-act="ok"]');
        ok.onclick = () => { modal.close(); resolve(true); };
        ok.focus();
    });
}

// ---------- Form dialog ----------

// fields: [{ name, label, type: 'text'|'number'|'select'|'textarea'|'date'|'password',
//            required, options: [{value,label}], value, step, min, placeholder }]
// Resolves to an object of values, or null if cancelled.
// Number fields come back as numbers (or null when left empty); other fields as trimmed strings.
function formDialog({ title, fields, submitText = 'Save', danger = false, intro = '', errorMessage = '' }) {
    return new Promise(resolve => {
        const fieldHtml = fields.map(f => {
            const id = 'fd-' + f.name;
            const value = f.value ?? '';
            let control;
            if (f.type === 'select') {
                control = `<select id="${id}">` + (f.options || []).map(o =>
                    `<option value="${escapeHtml(o.value)}"${String(o.value) === String(value) ? ' selected' : ''}>${escapeHtml(o.label)}</option>`
                ).join('') + '</select>';
            } else if (f.type === 'textarea') {
                control = `<textarea id="${id}" rows="3" placeholder="${escapeHtml(f.placeholder || '')}">${escapeHtml(value)}</textarea>`;
            } else {
                control = `<input id="${id}" type="${f.type || 'text'}" value="${escapeHtml(value)}"` +
                    (f.step ? ` step="${f.step}"` : '') +
                    (f.min !== undefined ? ` min="${f.min}"` : '') +
                    ` placeholder="${escapeHtml(f.placeholder || '')}" autocomplete="off"/>`;
            }
            return `<div id="fd-wrap-${f.name}"><label for="${id}">${escapeHtml(f.label)}${f.required ? ' *' : ''}</label>${control}
                    <div class="field-error" id="${id}-error"></div></div>`;
        }).join('');

        const modal = openModal({
            title,
            danger,
            bodyHtml: `
                ${intro ? `<p style="margin-bottom:8px;">${escapeHtml(intro)}</p>` : ''}
                <form id="fd-form" novalidate>
                    <div class="form-grid">${fieldHtml}</div>
                    <div class="field-error" id="fd-form-error">${escapeHtml(errorMessage)}</div>
                    <div class="modal-actions">
                        <button type="button" class="btn-secondary" data-act="cancel">Cancel</button>
                        <button type="submit" class="${danger ? 'btn-danger' : ''}">${escapeHtml(submitText)}</button>
                    </div>
                </form>`,
            onCancel: () => resolve(null)
        });

        const form = modal.box.querySelector('#fd-form');

        // A field with a visible(values) function is shown only while that returns true
        const currentValues = () => {
            const current = {};
            for (const f of fields) current[f.name] = modal.box.querySelector('#fd-' + f.name).value.trim();
            return current;
        };
        const isVisible = f => !f.visible || Boolean(f.visible(currentValues()));
        const refreshVisibility = () => {
            for (const f of fields) {
                modal.box.querySelector('#fd-wrap-' + f.name).style.display = isVisible(f) ? '' : 'none';
            }
        };
        form.addEventListener('input', refreshVisibility);
        form.addEventListener('change', refreshVisibility);
        refreshVisibility();

        modal.box.querySelector('[data-act="cancel"]').onclick = () => { modal.close(); resolve(null); };

        form.onsubmit = event => {
            event.preventDefault();
            const result = {};
            let valid = true;
            for (const f of fields) {
                if (!isVisible(f)) continue;   // a hidden field is neither checked nor sent
                const el = modal.box.querySelector('#fd-' + f.name);
                const errorEl = modal.box.querySelector('#fd-' + f.name + '-error');
                const raw = el.value.trim();
                errorEl.textContent = '';
                if (f.required && raw === '') {
                    errorEl.textContent = 'Required';
                    valid = false;
                    continue;
                }
                if (f.type === 'number') {
                    if (raw === '') {
                        result[f.name] = null;
                    } else if (Number.isNaN(Number(raw))) {
                        errorEl.textContent = 'Enter a number';
                        valid = false;
                    } else if (f.min !== undefined && Number(raw) < Number(f.min)) {
                        errorEl.textContent = 'Must be at least ' + f.min;
                        valid = false;
                    } else {
                        result[f.name] = Number(raw);
                    }
                } else {
                    result[f.name] = raw;
                }
            }
            if (!valid) return;
            modal.close();
            resolve(result);
        };

        const first = modal.box.querySelector('input, select, textarea');
        if (first) first.focus();
    });
}

// ---------- Manager approval (PIN) ----------

// Asks for a manager's username and PIN. Resolves to { username, pin } (the shape the backend's
// ApprovalDTO expects) or null if cancelled.
async function askApproval(message = "This action needs a manager's approval", errorMessage = '') {
    const answer = await formDialog({
        title: 'Manager approval needed',
        intro: message,
        submitText: 'Approve',
        errorMessage,
        fields: [
            { name: 'username', label: 'Manager username', type: 'text', required: true },
            { name: 'pin', label: 'PIN', type: 'password', required: true }
        ]
    });
    return answer ? { username: answer.username, pin: answer.pin } : null;
}

// ---------- Collapsible sidebar ----------

function applySidebarCollapsed(collapsed) {
    document.body.classList.toggle('sidebar-collapsed', collapsed);
}

function toggleSidebar() {
    const collapsed = !document.body.classList.contains('sidebar-collapsed');
    applySidebarCollapsed(collapsed);
    try { localStorage.setItem('sidebarCollapsed', collapsed ? '1' : '0'); } catch (e) { /* storage unavailable */ }
}

// Remembers the choice; with no saved choice, starts collapsed on narrow windows.
function initSidebar() {
    let saved = null;
    try { saved = localStorage.getItem('sidebarCollapsed'); } catch (e) { /* storage unavailable */ }
    applySidebarCollapsed(saved === null ? window.innerWidth < 1100 : saved === '1');
}
