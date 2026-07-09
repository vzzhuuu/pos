let openSales = [
    { id: 'tab-1', label:'Sale 1', cart:[], selectedCustomer: null }
];
let activeTabId = 'tab-1';
let tabCounter = 1;

function getActiveTab() {
    return openSales.find(t => t.id === activeTabId);
}

function createNewTab() {
    tabCounter++;
    const newTab = { id: `tab-${tabCounter}`, label: `Sale ${tabCounter}`, cart: [], selectedCustomer: null };
    openSales.push(newTab);
    activeTabId = newTab.id;
    saveSalesState();
    renderSales();
}

function switchTab(tabId) {
    activeTabId = tabId;
    saveSalesState();
    renderSales();
}

function closeTab(tabId) {
    if (openSales.length === 1) {
        alert('Cannot close the last tab');
        return;
    }
    if (!confirm('Close this sale tab? Any unsaved cart will be lost.')) return;
    openSales = openSales.filter(t => t.id !== tabId);
    if (activeTabId === tabId) {
        activeTabId = openSales[0].id;
    }
    saveSalesState();
    renderSales();
}

function saveSalesState() {
    localStorage.setItem('openSales', JSON.stringify(openSales));
    localStorage.setItem('activeTabId', activeTabId);
    localStorage.setItem('tabCounter', tabCounter);
}

function loadSalesState() {
    const savedSales = localStorage.getItem('openSales');
    const savedActiveTab = localStorage.getItem('activeTabId');
    const savedCounter = localStorage.getItem('tabCounter');

    if (savedSales) {
        openSales = JSON.parse(savedSales);
        activeTabId = savedActiveTab;
        tabCounter = parseInt(savedCounter) || 1;
    }
}