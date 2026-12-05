// currentUser = { username, role, permissions: [...] } from GET /api/me
let currentUser = null;

function can(permission) {
    return !!currentUser && currentUser.permissions.includes(permission);
}

async function checkSession() {
    // Ask the server who we are. This also catches a saved login whose session has expired.
    try {
        currentUser = await request('GET', '/api/me', undefined, { skipSessionExpired: true });
        loadSalesState();
        showApp();
    } catch (error) {
        currentUser = null;
        await showLoginOrSetup();
    }
}

function showLogin() {
    document.getElementById('setup-screen').style.display = 'none';
    document.getElementById('app').style.display = 'none';
    document.getElementById('login-screen').style.display = 'flex';
}

function showApp() {
    document.getElementById('login-screen').style.display = 'none';
    document.getElementById('app').style.display = 'flex';
    document.getElementById('current-user').textContent = currentUser.username + ' (' + currentUser.role + ')';
    applyRoleVisibility();
    initSidebar();

    // Land on the dashboard if allowed, otherwise on the sales screen
    navigate(can('VIEW_REPORTS') ? 'dashboard' : 'sales');
    startBackupWarning();
    showAppVersion();
}

async function login() {
    const username = document.getElementById('login-username').value;
    const password = document.getElementById('login-password').value;
    const errorEl = document.getElementById('login-error');
    errorEl.textContent = '';

    try {
        // A wrong password is a 401 too, but it must not bounce us to "session expired".
        await apiPost('/api/users/login', { username, password }, { skipSessionExpired: true });
        currentUser = await apiGet('/api/me');
        document.getElementById('login-password').value = '';
        loadSalesState();
        showApp();
    } catch (error) {
        errorEl.textContent = error.message;
    }
}

async function logout() {
    try {
        await apiPost('/api/users/logout', {}, { skipSessionExpired: true });
    } catch (error) {
        // Logging out locally is enough if the server call fails.
    }
    currentUser = null;
    showLogin();
}

// Shows a sidebar link only if the user holds the permission in its data-permission attribute
// (no attribute = everyone). A group header disappears when all its links are hidden.
// The backend enforces every rule itself; this just keeps the menu tidy.
function applyRoleVisibility() {
    document.querySelectorAll('nav a').forEach(link => {
        const needed = link.getAttribute('data-permission');
        link.style.display = (!needed || can(needed)) ? '' : 'none';
    });
    document.querySelectorAll('.nav-group').forEach(group => {
        const anyVisible = Array.from(group.querySelectorAll('a')).some(a => a.style.display !== 'none');
        group.style.display = anyVisible ? '' : 'none';
    });
}

function handleSessionExpired() {
    currentUser = null;
    showLogin();
    toast('Your session has expired. Please sign in again.', 'warning');
}
