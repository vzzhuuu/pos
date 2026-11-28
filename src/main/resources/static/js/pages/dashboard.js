function renderDashboard() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Dashboard</h1>
        </div>
        <div id="dashboard-banners"></div>
        <div id="dashboard-cards">
            <div class="card">
                <span class="card-label">Today's sales</span>
                <span class="card-value" id="summary-sales">–</span>
            </div>
            <div class="card">
                <span class="card-label">Today's revenue</span>
                <span class="card-value" id="summary-revenue">–</span>
            </div>
            <div class="card">
                <span class="card-label">Outstanding debts</span>
                <span class="card-value" id="summary-debts">–</span>
                <small class="muted" id="summary-debts-total"></small>
            </div>
            <div class="card">
                <span class="card-label">Low stock items</span>
                <span class="card-value" id="summary-low-stock">–</span>
            </div>
        </div>

        <h2>Today's sales</h2>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Sale</th>
                    <th>Customer</th>
                    <th class="num">Amount</th>
                    <th>Payment</th>
                    <th>Time</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="recent-sales-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>

        <h2>Running out soon</h2>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th class="num">In stock</th>
                    <th class="num">Days until stockout</th>
                    <th class="num">Suggested reorder</th>
                </tr>
            </thead>
            <tbody id="reorder-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>

        <h2>Low stock</h2>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Category</th>
                    <th>Code</th>
                    <th class="num">Stock</th>
                    <th class="num">Alert level</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="low-stock-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadDashboard();
}

function dashboardStillOpen() {
    return !!document.getElementById('summary-sales');
}

async function loadDashboard() {
    try {
        const [today, debts, lowStock, reorderAlerts, pendingCost] = await Promise.all([
            apiGet('/api/dashboard/today'),
            apiGet('/api/dashboard/debts'),
            apiGet('/api/dashboard/low-stock'),
            apiGet('/api/reorder/alerts'),
            can('MANAGE_PURCHASES') ? apiGet('/api/pending-cost') : Promise.resolve([])
        ]);
        // the user may have clicked another page while this was loading
        if (!dashboardStillOpen()) return;

        if (pendingCost.length > 0) {
            const units = pendingCost.reduce((sum, p) => sum + p.pendingQuantity, 0);
            document.getElementById('dashboard-banners').innerHTML = `
                <div class="banner banner-warning">
                    ${pendingCost.length} product${pendingCost.length === 1 ? ' has' : 's have'} sales waiting for a purchase entry
                    (${units} unit${units === 1 ? '' : 's'}), so profit is overstated for now.
                    <button class="btn-small" style="margin-left:8px;" onclick="navigate('pendingCost')">Review</button>
                </div>`;
        }

        const owed = debts.reduce((sum, d) => sum + (Number(d.amountOwed) - Number(d.amountPaid)), 0);

        document.getElementById('summary-sales').textContent = today.salesCount;
        document.getElementById('summary-revenue').textContent = formatMoney(today.revenue);
        document.getElementById('summary-debts').textContent = debts.length;
        document.getElementById('summary-debts-total').textContent =
            debts.length > 0 ? `${formatMoney(owed)} still owed` : 'All paid up';
        document.getElementById('summary-low-stock').textContent = lowStock.length;

        const sales = today.sales.slice().sort((a, b) => String(b.date).localeCompare(String(a.date)));
        document.getElementById('recent-sales-tbody').innerHTML = sales.length === 0
            ? `<tr><td colspan="6">No sales yet today</td></tr>`
            : sales.map(sale => `
                <tr>
                    <td>${escapeHtml(sale.saleCode ?? sale.id)}</td>
                    <td>${escapeHtml(sale.customer?.name ?? 'Walk-in')}</td>
                    <td class="num">${formatMoney(sale.finalAmount)}</td>
                    <td>${paymentChip(sale.paymentStatus)}</td>
                    <td>${escapeHtml(String(sale.date).slice(11, 16))}</td>
                    <td><button class="btn-small" onclick="viewSale(${sale.id})">View</button></td>
                </tr>
            `).join('');

        document.getElementById('reorder-tbody').innerHTML = reorderAlerts.length === 0
            ? `<tr><td colspan="4">Nothing needs reordering right now</td></tr>`
            : reorderAlerts
                .slice().sort((a, b) => a.daysUntilStockout - b.daysUntilStockout)
                .map(alert => `
                <tr>
                    <td>${escapeHtml(alert.productName)}</td>
                    <td class="num">${alert.currentStock}</td>
                    <td class="num">${alert.daysUntilStockout}</td>
                    <td class="num">${alert.suggestedReorderQty}</td>
                </tr>
            `).join('');

        document.getElementById('low-stock-tbody').innerHTML = lowStock.length === 0
            ? `<tr><td colspan="6">No low stock items</td></tr>`
            : lowStock.slice().sort((a, b) => a.stock - b.stock).map(p => `
                <tr>
                    <td>${escapeHtml(p.name)}</td>
                    <td>${escapeHtml(p.category?.name ?? '')}</td>
                    <td>${escapeHtml(p.code)}</td>
                    <td class="num">${p.stock <= 0
                ? '<span class="chip chip-danger">Out of stock</span>'
                : `<span class="chip chip-warning">${p.stock}</span>`}</td>
                    <td class="num">${p.lowStockThreshold}</td>
                    <td>${can('MANAGE_PURCHASES')
                ? `<button class="btn-small btn-secondary" onclick="navigate('purchases')">Restock</button>` : ''}</td>
                </tr>
            `).join('');
    } catch (error) {
        showError(error);
    }
}