function navigate(page) {
    // Remove active from all links;
    document.querySelectorAll('nav a').forEach(a => a.classList.remove('active'));

    // Add active to clicked link
    document.querySelector(`nav a[onclick="navigate('${page}')"]`).classList.add('active');

    const titles = {
        'dashboard': 'Dashboard',
        'products': 'Products',
        'categories': 'Categories',
        'suppliers': 'Suppliers',
        'customers': 'Customers',
        'sales': 'Sales',
        'purchases': 'Purchases',
        'reports': 'Reports',
        'returns': 'Returns',
    };

    document.getElementById('page-title').textContent = titles[page] || page;

    if (page === 'dashboard') renderDashboard();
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
    else if (page === 'purchases') renderPurchases();
    else if (page === 'reports') renderReports();
}

function toggleNavGroup(groupId) {
    const items = document.getElementById(groupId);
    const group = items.closest('.nav-group');
    group.classList.toggle('expanded');
    items.classList.toggle('expanded');
}