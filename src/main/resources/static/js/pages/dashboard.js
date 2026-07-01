function renderDashboard() {
    document.getElementById('main-content').innerHTML = `
        <div id="dashboard-cards">
            <div class="card">
                <span>Today's Sales</span>
                <span id="summary-sales">0</span>
            </div>
            <div class="card">
                <span>Today's Revenue</span>
                <span id="summary-revenue">0</span>
            </div>
            <div class="card">
                <span>Outstanding Debts</span>
                <span id="summary-debts">0</span>
            </div>
            <div class="card">
                <span>Low Stock Items</span>
                <span id="summary-low-stock">0</span>
            </div>
        </div>

        <div id="recent-sales-container">
            <table id="recent-sales-table">
                <thead>
                    <tr>
                        <th>ID</th>
                        <th>Customer</th>
                        <th>Amount</th>
                        <th>Payment Status</th>
                        <th>Date</th>
                    </tr>
                </thead>
                <tbody id="recent-sales-tbody">
                    <tr><td colspan="5">Loading...</td></tr>
                </tbody>
            </table>
        </div>

        <div id="reorder-container">
            <h2>Reorder Alerts</h2>
            <table id="reorder-table">
                <thead>
                    <tr>
                        <th>Product</th>
                        <th>Current Stock</th>
                        <th>Days Until Stockout</th>
                        <th>Suggested Reorder Qty</th>
                    </tr>
                </thead>
                <tbody id="reorder-tbody">
                    <tr><td colspan="4">Loading...</td></tr>
                </tbody>
            </table>
        </div>

        <div id="low-stock-container">
            <table id="low-stock-table">
                <thead>
                    <tr>
                        <th>ID</th>
                        <th>Category</th>
                        <th>Name</th>
                        <th>Code</th>
                        <th>Unit</th>
                        <th>Stock</th>
                    </tr>
                </thead>
                <tbody id="low-stock-tbody">
                    <tr><td colspan="6">Loading...</td></tr>
                </tbody>
            </table>
        </div>
    `;

    loadDashboard();
}

async function loadDashboard() {
    const today = await apiGet('/api/dashboard/today');
    const debts = await apiGet('/api/dashboard/debts');
    const lowStock = await apiGet('/api/dashboard/low-stock');

    // Update cards
    document.getElementById('summary-sales').textContent = today.salesCount;
    document.getElementById('summary-revenue').textContent = today.revenue.toLocaleString();
    document.getElementById('summary-debts').textContent = debts.length;
    document.getElementById('summary-low-stock').textContent = lowStock.length;

    // Recent sales table
    document.getElementById('recent-sales-tbody').innerHTML = today.sales.length === 0
        ? `<tr><td colspan="5">No sales today</td></tr>` : today.sales.map( sale => `
            <tr>
                <td>${sale.id}</td>
                <td>${sale.customer?.name || 'Retail'}</td>
                <td>${sale.finalAmount.toLocaleString()}</td>
                <td>${sale.paymentStatus}</td>
                <td>${sale.date}</td>
            </tr>
        `).join('');

    // Reorder alerts
    const reorderAlerts = await apiGet('/api/reorder/alerts');

    document.getElementById('reorder-tbody').innerHTML = reorderAlerts.length === 0
        ? `<tr><td colspan="4">No reorder alerts</td></tr>`
        : reorderAlerts.map (alert => `
            <tr>
                <td>${alert.productName}</td>
                <td>${alert.currentStock}</td>
                <td>${alert.daysUntilStockout}</td>
                <td>${alert.suggestedReorderQty}</td>
            </tr>
        `).join('');

    // Low stock table
    document.getElementById('low-stock-tbody').innerHTML = lowStock.length === 0
        ? `<tr><td colspan="6">No low stock items</td></tr>` : lowStock.map(p => `
            <tr>
                <td>${p.id}</td>
                <td>${p.category?.name}</td>
                <td>${p.name}</td>
                <td>${p.code}</td>
                <td>${p.unit}</td>
                <td>${p.stock}</td>
            </tr>
        `).join('');
}