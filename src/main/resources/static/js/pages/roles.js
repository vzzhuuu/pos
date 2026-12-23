// What each permission means, in plain words, grouped for the editor.
const PERMISSION_GROUPS = [
    { title: 'Selling', items: [
            ['MANAGE_CUSTOMERS', 'Add and edit customers'],
            ['SALE_RETURN', 'Process returns'],
            ['SALE_EDIT', 'Correct a finished sale'],
            ['SALE_REVERSE', 'Reverse a sale'],
            ['PRICE_OVERRIDE', 'Change a price at the till'],
            ['OVERRIDE_NEGATIVE_STOCK', 'Sell when stock shows none'],
            ['DEBT_PAYMENT', 'Take debt payments']
        ]},
    { title: 'Stock and purchasing', items: [
            ['MANAGE_PRODUCTS', 'Manage products and categories'],
            ['MANAGE_SUPPLIERS', 'Manage suppliers'],
            ['MANAGE_PURCHASES', 'Enter purchases'],
            ['PURCHASE_REVERSE', 'Reverse a purchase'],
            ['PURCHASE_COST_CORRECT', 'Correct a purchase price'],
            ['PAY_SUPPLIERS', 'Pay suppliers'],
            ['ADJUST_STOCK', 'Adjust stock counts']
        ]},
    { title: 'Reports and costs', items: [
            ['VIEW_REPORTS', 'See the dashboard, reports and stock status'],
            ['VIEW_COST', 'See buy prices, costs and profit']
        ]},
    { title: 'Administration', items: [
            ['MANAGE_USERS', 'Manage users and roles'],
            ['MANAGE_SETTINGS', 'Change shop settings'],
            ['VIEW_AUDIT_LOG', 'View the audit log']
        ]}
];

let rolesCache = [];

function prettyPermission(name) {
    for (const group of PERMISSION_GROUPS) {
        const hit = group.items.find(i => i[0] === name);
        if (hit) return hit[1];
    }
    const text = String(name).toLowerCase().replace(/_/g, ' ');
    return text.charAt(0).toUpperCase() + text.slice(1);
}

async function renderRoles() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Roles & Permissions</h1>
            <span class="spacer"></span>
            <button onclick="openRoleEditor(null)">New role</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Role</th>
                    <th>Description</th>
                    <th class="num">Permissions</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="roles-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;
    try {
        rolesCache = await apiGet('/api/roles');
    } catch (error) {
        showError(error);
        return;
    }
    const tbody = document.getElementById('roles-tbody');
    if (!tbody) return;
    tbody.innerHTML = rolesCache.map(role => {
        const isAdmin = role.name === 'ADMIN';
        return `
        <tr>
            <td><strong>${escapeHtml(role.name)}</strong> ${isAdmin ? '<span class="chip chip-info">Built in</span>' : ''}</td>
            <td>${escapeHtml(role.description ?? '')}</td>
            <td class="num">${isAdmin ? 'Everything' : role.permissions.length}</td>
            <td style="white-space:nowrap;">
                ${isAdmin ? '' : `
                    <button class="btn-small" onclick="openRoleEditor('${escapeHtml(role.name)}')">Edit</button>
                    <button class="btn-small btn-danger" onclick="deleteRole('${escapeHtml(role.name)}')">Delete</button>`}
            </td>
        </tr>`;
    }).join('');
}

async function openRoleEditor(name) {
    const role = name ? rolesCache.find(r => r.name === name) : null;
    if (name && !role) return;

    let allPermissions;
    try {
        allPermissions = await apiGet('/api/roles/permissions');
    } catch (error) {
        showError(error);
        return;
    }

    // anything the server knows about that has no friendly group yet goes under "Other"
    const known = new Set(PERMISSION_GROUPS.flatMap(g => g.items.map(i => i[0])));
    const extras = allPermissions.filter(p => !known.has(p));
    const groups = extras.length > 0
        ? PERMISSION_GROUPS.concat([{ title: 'Other', items: extras.map(p => [p, prettyPermission(p)]) }])
        : PERMISSION_GROUPS;
    const granted = new Set(role ? role.permissions : []);

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderRoles()">← Back</button>
            <h1>${role ? 'Edit role: ' + escapeHtml(role.name) : 'New role'}</h1>
        </div>
        <div class="banner banner-info">Changes apply straight away. Menus on a signed-in person's screen update when they reload.</div>
        <form id="role-form" onsubmit="saveRole(event, ${role ? `'${escapeHtml(role.name)}'` : 'null'})" novalidate style="max-width: 640px;">
            <label for="role-name">Role name *</label>
            <input type="text" id="role-name" value="${escapeHtml(role?.name ?? '')}" ${role ? 'disabled' : ''}
                   placeholder="e.g. Supervisor" maxlength="30"/>

            <label for="role-description">Description</label>
            <input type="text" id="role-description" value="${escapeHtml(role?.description ?? '')}"
                   placeholder="What is this role for?"/>

            ${groups.map(group => `
                <h2 style="margin-top:24px;">${escapeHtml(group.title)}</h2>
                ${group.items.map(([perm, label]) => `
                    <label style="display:flex; align-items:center; gap:8px; font-weight:normal; margin:6px 0;">
                        <input type="checkbox" class="role-perm" value="${perm}" ${granted.has(perm) ? 'checked' : ''}
                               style="width:auto; margin:0;"/>
                        ${escapeHtml(label)}
                    </label>`).join('')}
            `).join('')}

            <div class="field-error" id="role-error"></div>
            <button type="submit" style="margin-top:16px;">${role ? 'Save changes' : 'Create role'}</button>
        </form>
    `;
}

async function saveRole(event, existingName) {
    event.preventDefault();
    const errorBox = document.getElementById('role-error');
    errorBox.textContent = '';

    const name = existingName ?? document.getElementById('role-name').value.trim();
    if (!name) {
        errorBox.textContent = 'Role name is required';
        return;
    }
    const permissions = [...document.querySelectorAll('.role-perm:checked')].map(box => box.value);
    const body = {
        name,
        description: document.getElementById('role-description').value.trim(),
        permissions
    };

    try {
        if (existingName) await apiPut(`/api/roles/${encodeURIComponent(existingName)}`, body);
        else await apiPost('/api/roles', body);
        toast(existingName ? 'Role updated' : 'Role created');
        renderRoles();
    } catch (error) {
        showError(error);
    }
}

async function deleteRole(name) {
    const ok = await confirmDialog({
        title: 'Delete role?',
        message: `Delete the role ${name}? This only works if nobody is using it.`,
        confirmText: 'Delete role',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/roles/${encodeURIComponent(name)}`);
        toast('Role deleted');
        renderRoles();
    } catch (error) {
        showError(error);
    }
}