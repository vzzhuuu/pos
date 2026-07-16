function renderStockExpiry() {
    document.getElementById('main-content').innerHTML = `
        <h1>Stock & Expiry</h1>

        <div id="valuation-card" class="card" style="max-width: 300px; margin-bottom: 24px;">
            <span class="card-label">Total Inventory Value</span>
            <span class="card-value" id="valuation-total">Loading...</span>
        </div>

        <h2>Expiring Products</h2>
        <label>Show items expiring within</label>
        <select id="expiry-days" onchange="loadExpiringBatches()">
            <option value="7">7 days</option>
            <option value="30" selected>30 days</option>
            <option value="90">90 days</option>
            <option value="365">1 year</option>
        </select>

        <table class="data-table" style="margin-top: 12px;">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Supplier</th>
                    <th>Quantity Remaining</th>
                    <th>Expiry Date</th>
                </tr>
            </thead>
            <tbody id="expiring-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadValuation();
    loadExpiringBatches();
}

async function loadValuation() {
    const data = await apiGet('/api/stock/valuation');
    document.getElementById('valuation-total').textContent = data.totalValue.toLocaleString();
}

async function loadExpiringBatches() {
    const days = document.getElementById('expiry-days').value;
    const batches = await apiGet(`/api/stock/expiring?days=${days}`);
    const tbody = document.getElementById('expiring-tbody');

    if (batches.length === 0) {
        tbody.innerHTML = `<tr><td colspan="4">No products expiring within this period</td></tr>`;
        return;
    }

    tbody.innerHTML = batches.map(b => `
        <tr>
            <td>${b.product.name}</td>
            <td>${b.supplier?.name || 'N/A'}</td>
            <td>${b.quantityRemaining}</td>
            <td>${b.expiryDate}</td>
        </tr>
    `).join('');
}