let currentUser = null

function checkSession() {
    const saved = localStorage.getItem('currentUser');
    if (saved) {
        currentUser = JSON.parse(saved);
        showApp();
    } else {
        showLogin();
    }
}

function showLogin() {
    document.getElementById('app').style.display = 'none';
    document.getElementById('login-screen').style.display = 'flex';
}

function showApp() {
    document.getElementById('login-screen').style.display = 'none';
    document.getElementById('app').style.display = 'flex';
    document.getElementById('current-user').textContent = currentUser.username + ' (' + currentUser.role + ')';
    navigate('dashboard');
}

async function login() {
    const username = document.getElementById('login-username').value;
    const password = document.getElementById('login-password').value;

    try {
        const user = await apiPost('/api/users/login', { username, password });
        currentUser = user;
        localStorage.setItem('currentUser', JSON.stringify(user));
        showApp();
    } catch (error) {
        document.getElementById('login-error').textContent = 'Invalid username or password';
    }
}

function logout() {
    currentUser = null;
    localStorage.removeItem('currentUser');
    showLogin();
}