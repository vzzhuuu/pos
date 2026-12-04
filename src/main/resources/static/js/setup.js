// First-run setup. On a brand-new install there are no users yet, so instead of a login screen the
// owner sees a "create the administrator account" form. The server only accepts it while no user exists.

// Returns a message when the form isn't acceptable, or '' when it is
function setupProblem(username, password, confirm) {
    if (!username || !username.trim()) return 'Please choose a username';
    if (!password || password.length < 8) return 'The password must be at least 8 characters';
    if (password !== confirm) return 'The two passwords do not match';
    return '';
}

// Called when nobody is signed in: shows the setup form on a fresh install, the login screen otherwise
async function showLoginOrSetup() {
    try {
        const status = await request('GET', '/api/setup/status', undefined, { skipSessionExpired: true });
        if (status && status.needsSetup) {
            showSetup();
            return;
        }
    } catch (error) {
        // Can't reach the server: fall through to the login screen, which will show the problem
    }
    showLogin();
}

function showSetup() {
    document.getElementById('app').style.display = 'none';
    document.getElementById('login-screen').style.display = 'none';
    document.getElementById('setup-screen').style.display = 'flex';
    document.getElementById('setup-username').focus();
}

async function createFirstAdmin() {
    const username = document.getElementById('setup-username').value.trim();
    const password = document.getElementById('setup-password').value;
    const confirm = document.getElementById('setup-confirm').value;
    const errorEl = document.getElementById('setup-error');
    errorEl.textContent = '';

    const problem = setupProblem(username, password, confirm);
    if (problem) {
        errorEl.textContent = problem;
        return;
    }

    try {
        await apiPost('/api/setup/admin', { username, password }, { skipSessionExpired: true });
        // The account exists now, so sign in with it straight away
        await apiPost('/api/users/login', { username, password }, { skipSessionExpired: true });
        currentUser = await apiGet('/api/me');
        document.getElementById('setup-password').value = '';
        document.getElementById('setup-confirm').value = '';
        document.getElementById('setup-screen').style.display = 'none';
        loadSalesState();
        showApp();
        toast('Welcome! Your administrator account is ready.');
    } catch (error) {
        errorEl.textContent = error.message;
    }
}