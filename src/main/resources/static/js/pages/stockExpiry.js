function renderStockExpiry() {
    const showValue = can('VIEW_COST');
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Stock & Expiry</h1>
        </div>

        ${showValue ? `
        <div id="dashboard-cards">
            <div class="card">
                <span class="card-label">Total inventory value (at cost)</span>
                <span class="card-value" id="valuation-total">–</span>
                <small class="muted" id="valuation-batches"></small>
            </div>
        </div>` : ''}

        <div class="page-actions">
            <h2 style="margin:0;">Expiring products</h2>
            <span class="spacer"></span>
            <label for="expiry-days" style="margin:0;">Expiring within</label>
            <select id="expiry-days" onchange="loadExpiringBatches()" style="margin:0;">
                <option value="7">7 days</option>
                <option value="30">30 days</option>
                <option value="60" selected>60 days</option>
                <option value="90">90 days</option>
                <option value="365">1 year</option>
            </select>
        </div>

        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Supplier</th>
                    <th class="num">Quantity left</th>
                    <th>Expiry date</th>
                    <th>Status</th>
                </tr>
            </thead>
            <tbody id="expiring-tbody">
                <tr><td colspan="5">Loading...</td></tr>
            </tbody>
        </table>
    `;

    if (showValue) loadValuation();
    loadExpiringBatches();
}

async function loadValuation() {
    try {
        const data = await apiGet('/api/stock/valuation');
        const total = document.getElementById('valuation-total');
        if (!total) return;
        total.textContent = formatMoney(data.totalValue);
        document.getElementById('valuation-batches').textContent = `${data.totalBatches} batches on record`;
    } catch (error) {
        showError(error);
    }
}

function expiryStatusChip(expiryDate) {
    const msPerDay = 24 * 60 * 60 * 1000;
    const days = Math.ceil((new Date(expiryDate) - new Date()) / msPerDay);
    if (days < 0) return '<span class="chip chip-danger">Expired</span>';
    if (days <= 30) return `<span class="chip chip-danger">${days} day${days === 1 ? '' : 's'} left</span>`;
    if (days <= 60) return `<span class="chip chip-warning">${days} days left</span>`;
    return `<span class="chip chip-info">${days} days left</span>`;
}

async function loadExpiringBatches() {
    const select = document.getElementById('expiry-days');
    if (!select) return;
    try {
        const batches = await apiGet(`/api/stock/expiring?days=${select.value}`);
        const tbody = document.getElementById('expiring-tbody');
        if (!tbody) return;

        if (batches.length === 0) {
            tbody.innerHTML = `<tr><td colspan="5">Nothing expires within this period</td></tr>`;
            return;
        }

        tbody.innerHTML = batches
            .slice().sort((a, b) => String(a.expiryDate).localeCompare(String(b.expiryDate)))
            .map(b => `
                <tr>
                    <td>${escapeHtml(b.product?.name ?? '')}</td>
                    <td>${escapeHtml(b.supplier?.name ?? 'N/A')}</td>
                    <td class="num">${b.quantityRemaining}</td>
                    <td>${escapeHtml(String(b.expiryDate).slice(0, 10))}</td>
                    <td>${expiryStatusChip(b.expiryDate)}</td>
                </tr>
            `).join('');
    } catch (error) {
        showError(error);
    }
}
