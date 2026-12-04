let usersCache = [];

// Active people first, then by name
function sortUsers(list) {
    return [...list].sort((a, b) =>
        (b.active - a.active) || a.username.localeCompare(b.username, undefined, { sensitivity: 'base' }));
}

// Renaming your own account would sign you out (the session is tied to the old name), so ask another admin to do it
function ownRenameProblem(existing, newUsername, me) {
    if (existing && me && existing.username === me.username && newUsername !== existing.username) {
        return 'You can\'t rename your own account. Ask another admin to do it';
    }
    return '';
}

async function renderUsers() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Users</h1>
            <span class="spacer"></span>
            <button onclick="showUserForm(null)">Add user</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Username</th>
                    <th>Role</th>
                    <th>Status</th>
                    <th>Added</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="users-tbody">
                <tr><td colspan="5">Loading...</td></tr>
            </tbody>
        </table>
        <p class="muted" style="margin-top:12px;">
            When someone leaves, deactivate them rather than deleting. They can no longer sign in or approve
            with their PIN, and their past sales and purchases stay on record.
        </p>
    `;
    try {
        usersCache = sortUsers(await apiGet('/api/users'));
    } catch (error) {
        showError(error);
        return;
    }
    const tbody = document.getElementById('users-tbody');
    if (!tbody) return;
    tbody.innerHTML = usersCache.map(user => {
        const isMe = currentUser && user.username === currentUser.username;
        return `
        <tr${user.active ? '' : ' class="muted"'}>
            <td><strong>${escapeHtml(user.username)}</strong> ${isMe ? '<span class="chip chip-info">You</span>' : ''}</td>
            <td>${escapeHtml(user.role)}</td>
            <td>${user.active
            ? '<span class="chip chip-success">Active</span>'
            : '<span class="chip chip-warning">Inactive</span>'}</td>
            <td>${escapeHtml(String(user.createdAt ?? '').slice(0, 10))}</td>
            <td style="white-space:nowrap;">
                <button class="btn-small" onclick="showUserForm(${user.id})">Edit</button>
                ${user.active
            ? (isMe ? '' : `<button class="btn-small" onclick="deactivateUser(${user.id})">Deactivate</button>`)
            : `<button class="btn-small" onclick="reactivateUser(${user.id})">Reactivate</button>`}
                ${isMe ? '' : `<button class="btn-small btn-danger" onclick="deleteUser(${user.id})">Delete</button>`}
            </td>
        </tr>`;
    }).join('');
}

// One form for add (no id) and edit (id of an existing user). A server refusal reopens the form
// with what was typed, so nothing has to be retyped.
async function showUserForm(id) {
    const existing = id ? usersCache.find(u => u.id === id) : null;
    if (id && !existing) return;

    let roles;
    try {
        roles = await apiGet('/api/roles');
    } catch (error) {
        showError(error);
        return;
    }

    let typed = {};
    let errorMessage = '';
    while (true) {
        const values = await formDialog({
            title: existing ? 'Edit user' : 'Add user',
            submitText: existing ? 'Save changes' : 'Add user',
            intro: existing ? 'Leave the password empty to keep the current one.' : '',
            errorMessage,
            fields: [
                { name: 'username', label: 'Username', type: 'text', required: true,
                    value: typed.username ?? existing?.username },
                { name: 'role', label: 'Role', type: 'select', required: true,
                    value: typed.role ?? existing?.role ?? '',
                    options: roles.map(r => ({ value: r.name, label: r.name })) },
                { name: 'password', label: existing ? 'New password (8+ characters)' : 'Password (8+ characters)',
                    type: 'password', required: !existing, value: typed.password }
            ]
        });
        if (!values) return;
        typed = values;

        const problem = ownRenameProblem(existing, values.username, currentUser);
        if (problem) {
            errorMessage = problem;
            continue;
        }

        const body = { username: values.username, role: values.role };
        if (values.password) body.password = values.password;
        try {
            if (existing) {
                await apiPut(`/api/users/${id}`, body);
                toast('User updated');
            } else {
                await apiPost('/api/users', body);
                toast('User added');
            }
            renderUsers();
            return;
        } catch (error) {
            if (error && (error.code === 'CANCELLED' || error.code === 'NOT_SIGNED_IN')) return;
            errorMessage = (error && error.message) || 'Something went wrong';
        }
    }
}

async function deactivateUser(id) {
    const user = usersCache.find(u => u.id === id);
    const ok = await confirmDialog({
        title: 'Deactivate user?',
        message: `${user ? user.username : 'This user'} will no longer be able to sign in or approve with a PIN. ` +
            'Their past sales and purchases stay on record, and you can reactivate them any time.',
        confirmText: 'Deactivate',
        danger: true
    });
    if (!ok) return;
    try {
        await apiPut(`/api/users/${id}/deactivate`);
        toast('User deactivated');
        renderUsers();
    } catch (error) {
        showError(error);
    }
}

async function reactivateUser(id) {
    try {
        await apiPut(`/api/users/${id}/reactivate`);
        toast('User reactivated');
        renderUsers();
    } catch (error) {
        showError(error);
    }
}

async function deleteUser(id) {
    const user = usersCache.find(u => u.id === id);
    const ok = await confirmDialog({
        title: 'Delete user?',
        message: `Delete ${user ? user.username : 'this user'}? This only works for someone with no recorded sales or ` +
            'purchases. For anyone who has used the system, deactivate them instead.',
        confirmText: 'Delete user',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/users/${id}`);
        toast('User deleted');
        renderUsers();
    } catch (error) {
        showError(error);
    }
}