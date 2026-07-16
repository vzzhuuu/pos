let currentUser = null

function checkSession() {
    const saved = localStorage.getItem('currentUser');
    if (saved) {
        currentUser = JSON.parse(saved);
        loadSalesState();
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
    applyRoleVisibility();

    if (currentUser.role === 'CASHIER') {
        navigate('sales');
    } else {
        navigate('dashboard');
    }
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
        document.getElementById('login-error').textContent = 'Error: ' + error.message;
    }
}

function logout() {
    currentUser = null;
    localStorage.removeItem('currentUser');
    showLogin();
}

function applyRoleVisibility() {
    const navLinks = document.querySelectorAll('nav a');
    navLinks.forEach(link => {
        const requiredRole = link.getAttribute('data-role');
        if (requiredRole === 'ALL' || requiredRole === currentUser.role) {
            link.style.display = '';
        } else {
            link.style.display = 'none';
        }
    });
}

function handleSessionExpired() {
    localStorage.removeItem('currentUser');
    currentUser = null;
    showLogin();
}