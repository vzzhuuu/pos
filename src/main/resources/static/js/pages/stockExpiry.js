// How many days before expiry counts as "near". The real value comes from Settings.
let nearExpiryDays = 90;

async function loadNearExpiryDays() {
    try {
        const all = await apiGet('/api/settings');
        if (all.length > 0 && all[0].nearExpiryDays) nearExpiryDays = all[0].nearExpiryDays;
    } catch (error) {
        // keep the default
    }
}

// For the sale screen: speaks up only when the batch about to be sold is inside the near-expiry window
function nearExpiryNotice(expiryDate) {
    if (!expiryDate) return '';
    const days = Math.ceil((new Date(expiryDate) - new Date()) / (24 * 60 * 60 * 1000));
    if (days <= 0 || days > nearExpiryDays) return '';
    return `<span class="chip chip-warning">Next batch expires in ${days} day${days === 1 ? '' : 's'}</span>`;
}

async function renderStockExpiry() {
    await loadNearExpiryDays();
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
                ${[...new Set([7, 30, 60, 90, 365, nearExpiryDays])].sort((a, b) => a - b).map(d => `
                    <option value="${d}" ${d === nearExpiryDays ? 'selected' : ''}>${d === 365 ? '1 year' : d + ' days'}</option>
                `).join('')}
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
    if (!expiryDate) return '';
    const msPerDay = 24 * 60 * 60 * 1000;
    const diff = new Date(expiryDate) - new Date();
    if (diff <= 0) return '<span class="chip chip-danger">Expired</span>';
    const days = Math.ceil(diff / msPerDay);
    const text = `${days} day${days === 1 ? '' : 's'} left`;
    if (days <= nearExpiryDays) return `<span class="chip chip-warning">${text}</span>`;
    return `<span class="chip chip-info">${text}</span>`;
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
