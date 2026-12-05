// Shows which version of the program is running, at the bottom of the menu
async function showAppVersion() {
    const el = document.getElementById('app-version');
    if (!el) return;
    try {
        const info = await apiGet('/api/version');
        el.textContent = 'Version ' + info.version;
    } catch (error) {
        el.textContent = '';
    }
}