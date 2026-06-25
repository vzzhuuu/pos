function navigate(page) {
    const content = document.getElementById('main-content');

    if (page === 'dashboard') renderDashboard();
    else if (page === 'products') renderProducts();
    else if (page === 'categories') renderCategories();
    else if (page === 'suppliers') renderSuppliers();
    else if (page === 'customers') renderCustomers();
    else if (page === 'sales') renderSales();
    else if (page === 'purchases') renderPurchases();
    else if (page === 'reports') renderReports();
}