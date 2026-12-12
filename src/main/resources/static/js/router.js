const PAGE_TITLES = {
    'auditLog': 'Audit Log',
    'dashboard': 'Dashboard',
    'sales': 'New Sale',
    'salesHistory': 'Sales History',
    'returns': 'Returns',
    'products': 'Products',
    'categories': 'Categories',
    'suppliers': 'Suppliers',
    'stockExpiry': 'Stock & Expiry',
    'customers': 'Customers',
    'purchases': 'Purchases',
    'pendingCost': 'Missing Purchases',
    'purchaseHistory': 'Purchase History',
    'debts': 'Debts',
    'reports': 'Reports',
    'settings': 'Settings',
    'roles': 'Roles & Permissions',
    'users': 'Users',
    'receivePayment': 'Receive Payment',
};

// A page with unsaved work sets this. It is asked before the person moves to another page.
let pageLeaveGuard = null;

async function navigate(page) {
    if (pageLeaveGuard) {
        if (!(await pageLeaveGuard())) return;
        pageLeaveGuard = null;
    }
    // Remove active from all links, then mark the one for this page
    document.querySelectorAll('nav a').forEach(a => a.classList.remove('active'));
    const link = document.querySelector(`nav a[onclick="navigate('${page}')"]`);
    if (link) link.classList.add('active');

    document.getElementById('page-title').textContent = PAGE_TITLES[page] || page;

    if (page === 'dashboard') renderDashboard();
    else if (page === 'auditLog') renderAuditLog();
    else if (page === 'settings') renderSettings();
    else if (page === 'products') renderProducts();
    else if (page === 'categories') renderCategories();
    else if (page === 'suppliers') renderSuppliers();
    else if (page === 'customers') renderCustomers();
    else if (page === 'sales') renderSales();
    else if (page === 'salesHistory') renderSalesHistory();
    else if (page === 'stockExpiry') renderStockExpiry();
    else if (page === 'returns') renderReturns();
    else if (page === 'debts') renderDebts();
    else if (page === 'receivePayment') renderReceivePayment();
    else if (page === 'purchases') renderPurchases();
    else if (page === 'pendingCost') renderPendingCost();
    else if (page === 'purchaseHistory') renderPurchaseHistory();
    else if (page === 'reports') renderReports();
    else if (page === 'roles') renderRoles();
    else if (page === 'users') renderUsers();
}