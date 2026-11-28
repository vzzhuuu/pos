// Sales made before their purchase was entered. The cost of those units is unknown until the purchase is recorded.
async function renderPendingCost() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Missing Purchases</h1>
        </div>
        <div class="banner banner-info">
            These products were sold when the system had no stock on record for them, so the cost of those
            units is unknown and profit is overstated. Enter the purchase and the cost fills in automatically.
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th class="num">Units sold without a purchase</th>
                    <th>Sales</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="pending-cost-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;

    try {
        const pending = await apiGet('/api/pending-cost');
        const tbody = document.getElementById('pending-cost-tbody');
        if (!tbody) return;

        if (pending.length === 0) {
            tbody.innerHTML = `<tr><td colspan="4">Nothing is waiting. Every sale has a cost.</td></tr>`;
            return;
        }
        tbody.innerHTML = pending.map(p => {
            const shown = p.sales.slice(0, 3).map(s =>
                `<button class="btn-small btn-secondary" onclick="viewSale(${s.saleId})">${escapeHtml(s.saleCode)} (${s.quantity})</button>`
            ).join(' ');
            const more = p.sales.length > 3 ? ` <span class="muted">+${p.sales.length - 3} more</span>` : '';
            return `
                <tr>
                    <td>${escapeHtml(p.productName)}</td>
                    <td class="num">${p.pendingQuantity}</td>
                    <td>${shown}${more}</td>
                    <td>${can('MANAGE_PURCHASES')
                ? `<button class="btn-small" onclick="enterPurchaseFor(${p.productId}, ${p.pendingQuantity})">Enter purchase</button>` : ''}</td>
                </tr>`;
        }).join('');
    } catch (error) {
        showError(error);
    }
}

function enterPurchaseFor(productId, quantity) {
    purchasePrefill = { productId, quantity };
    navigate('purchases');
}