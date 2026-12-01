let currentPurchaseHistoryData = [];
let purchaseHistoryPage = 0;
let purchaseHistoryTotalPages = 0;
let purchaseHistoryTotal = 0;
let purchaseHistoryTimer = null;
let purchaseHistoryRequest = 0;

function formatPurchaseDate(value) {
    return value ? String(value).slice(0, 16).replace('T', ' ') : '';
}

function purchaseStateChip(purchase) {
    if (purchase.status === 'REVERSED') return '<span class="chip chip-danger">Reversed</span>';
    return '<span class="chip chip-success">Posted</span>';
}

function renderPurchaseHistory() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderPurchases()">← New purchase</button>
            <h1>Purchase History</h1>
            <span class="spacer"></span>
            <input type="month" id="purchase-history-month"/>
            <button onclick="loadPurchaseHistory()">Filter</button>
            <button class="btn-secondary" onclick="clearPurchaseHistoryFilter()">Show all</button>
            <input type="text" id="purchase-history-search" placeholder="Search by supplier..."
                   oninput="filterPurchaseHistoryTable()" style="width: 260px; margin: 0;"/>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Purchase</th>
                    <th>Supplier</th>
                    <th class="num">Total</th>
                    <th>Date</th>
                    <th>Entered by</th>
                    <th>Status</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="purchase-history-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
        <div id="purchase-history-pager" class="page-actions"></div>
    `;

    const now = new Date();
    document.getElementById('purchase-history-month').value =
        `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
    loadPurchaseHistory();
}

async function loadPurchaseHistory(page = 0) {
    const thisRequest = ++purchaseHistoryRequest;   // ignore an older, slower response that arrives late
    try {
        const month = document.getElementById('purchase-history-month').value;
        const text = document.getElementById('purchase-history-search').value.trim();
        const params = new URLSearchParams({ page: page, size: 50 });
        if (month) params.set('month', month);
        if (text) params.set('q', text);
        const result = await apiGet('/api/purchases/search?' + params.toString());
        if (thisRequest !== purchaseHistoryRequest) return;
        purchaseHistoryPage = result.page;
        purchaseHistoryTotalPages = result.totalPages;
        purchaseHistoryTotal = result.totalElements;
        currentPurchaseHistoryData = result.content;
        renderPurchaseHistoryRows(result.content);
        renderPurchaseHistoryPager();
    } catch (error) {
        showError(error);
    }
}

// The search box asks the server, after a short pause so every keystroke isn't a request
function filterPurchaseHistoryTable() {
    clearTimeout(purchaseHistoryTimer);
    purchaseHistoryTimer = setTimeout(() => loadPurchaseHistory(0), 300);
}

function renderPurchaseHistoryRows(rows) {
    const tbody = document.getElementById('purchase-history-tbody');
    if (rows.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No purchases found</td></tr>`;
        return;
    }
    tbody.innerHTML = rows.map(p => `
        <tr>
            <td>#${p.id}</td>
            <td>${escapeHtml(p.supplier?.name ?? '')}</td>
            <td class="num">${formatMoney(p.totalAmount)}</td>
            <td>${escapeHtml(formatPurchaseDate(p.date))}</td>
            <td>${escapeHtml(p.user?.username ?? '')}</td>
            <td>${purchaseStateChip(p)}</td>
            <td><button class="btn-small" onclick="viewPurchase(${p.id})">View</button></td>
        </tr>
    `).join('');
}

function renderPurchaseHistoryPager() {
    const pager = document.getElementById('purchase-history-pager');
    if (!pager) return;
    if (purchaseHistoryTotalPages <= 1) {
        pager.innerHTML = `<span class="muted">${purchaseHistoryTotal} purchase${purchaseHistoryTotal === 1 ? '' : 's'}</span>`;
        return;
    }
    pager.innerHTML = `
        <button class="btn-secondary" ${purchaseHistoryPage === 0 ? 'disabled' : ''}
                onclick="loadPurchaseHistory(${purchaseHistoryPage - 1})">Previous</button>
        <span class="muted">Page ${purchaseHistoryPage + 1} of ${purchaseHistoryTotalPages} · ${purchaseHistoryTotal} purchases</span>
        <button class="btn-secondary" ${purchaseHistoryPage >= purchaseHistoryTotalPages - 1 ? 'disabled' : ''}
                onclick="loadPurchaseHistory(${purchaseHistoryPage + 1})">Next</button>`;
}

function clearPurchaseHistoryFilter() {
    document.getElementById('purchase-history-month').value = '';
    document.getElementById('purchase-history-search').value = '';
    loadPurchaseHistory();
}

async function viewPurchase(purchaseId) {
    let purchase, items;
    try {
        purchase = await apiGet(`/api/purchases/${purchaseId}`);
        items = await apiGet(`/api/purchase_items/purchase/${purchaseId}`);
    } catch (error) {
        showError(error);
        return;
    }

    const reversed = purchase.status === 'REVERSED';

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderPurchaseHistory()">← Back</button>
            <h1>Purchase #${purchase.id}</h1>
            ${purchaseStateChip(purchase)}
            <span class="spacer"></span>
            ${reversed ? '' : `
                <button onclick="editPurchaseHeaderDialog(${purchaseId})">Edit supplier / date</button>
                <button class="btn-danger" onclick="reversePurchaseDialog(${purchaseId})">Reverse purchase</button>`}
        </div>
        ${reversed ? `<div class="banner banner-warning">This purchase was reversed. Its stock was taken back out. It stays here for the record.</div>` : ''}
        <div class="detail-grid">
            <div><span>Supplier</span><strong>${escapeHtml(purchase.supplier?.name ?? '')}</strong></div>
            <div><span>Date</span><strong>${escapeHtml(formatPurchaseDate(purchase.date))}</strong></div>
            <div><span>Entered by</span><strong>${escapeHtml(purchase.user?.username ?? '')}</strong></div>
            <div><span>Total</span><strong>${formatMoney(purchase.totalAmount)}</strong></div>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Unit</th>
                    <th class="num">Qty</th>
                    <th class="num">Base price</th>
                    <th class="num">Discount</th>
                    <th class="num">Buy price</th>
                    <th class="num">Tax</th>
                    <th>Expiry</th>
                    <th class="num">Subtotal</th>
                    <th></th>
                </tr>
            </thead>
            <tbody>
                ${items.map(item => `
                    <tr>
                        <td>${escapeHtml(item.product?.name ?? '')}</td>
                        <td>${escapeHtml(item.productUnit?.unitName || item.product?.unit || '')}</td>
                        <td class="num">${item.quantity}</td>
                        <td class="num">${formatMoney(item.basePrice)}</td>
                        <td class="num">${formatMoney(item.supplierDiscount)}${item.discountType === 'percent' ? '%' : ''}</td>
                        <td class="num">${formatMoney(item.buyPrice)}</td>
                        <td class="num">${formatMoney(item.tax)}</td>
                        <td>${item.expiryDate ? escapeHtml(String(item.expiryDate).slice(0, 10)) : '<span class="muted">none</span>'}</td>
                        <td class="num">${formatMoney(item.subtotal)}</td>
                        <td style="white-space:nowrap;">
                            ${reversed ? '' : `
                                <button class="btn-small btn-secondary" onclick="correctExpiryDialog(${purchaseId}, ${item.id}, '${item.expiryDate ? String(item.expiryDate).slice(0, 10) : ''}')">Fix expiry</button>
                                <button class="btn-small btn-secondary" onclick="correctCostDialog(${purchaseId}, ${item.id}, ${Number(item.buyPrice)})">Fix cost</button>`}
                        </td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

async function reversePurchaseDialog(purchaseId) {
    const answer = await formDialog({
        title: 'Reverse purchase',
        danger: true,
        submitText: 'Reverse purchase',
        intro: 'This takes the whole purchase back out of stock. It only works while none of its stock has been sold or adjusted. It stays in the history as reversed.',
        fields: [
            { name: 'reason', label: 'Reason', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    try {
        await apiPost(`/api/purchases/${purchaseId}/reverse`, { reason: answer.reason });
        toast('Purchase reversed');
        viewPurchase(purchaseId);
    } catch (error) {
        showError(error);
    }
}

async function editPurchaseHeaderDialog(purchaseId) {
    let purchase, suppliers;
    try {
        purchase = await apiGet(`/api/purchases/${purchaseId}`);
        suppliers = await apiGet('/api/suppliers');
    } catch (error) {
        showError(error);
        return;
    }
    const currentDate = String(purchase.date).slice(0, 10);

    const answer = await formDialog({
        title: 'Edit supplier / date',
        submitText: 'Save changes',
        fields: [
            {
                name: 'supplierId', label: 'Supplier', type: 'select',
                value: purchase.supplier?.id,
                options: suppliers.map(s => ({ value: s.id, label: s.name }))
            },
            { name: 'date', label: 'Date', type: 'date', value: currentDate, required: true },
            { name: 'reason', label: 'Reason', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    const payload = { reason: answer.reason };
    if (Number(answer.supplierId) !== purchase.supplier?.id) payload.supplierId = Number(answer.supplierId);
    if (answer.date !== currentDate) payload.date = `${answer.date}T12:00:00`;

    if (payload.supplierId === undefined && payload.date === undefined) {
        toast('Nothing was changed', 'warning');
        return;
    }
    try {
        await apiPut(`/api/purchases/${purchaseId}/header`, payload);
        toast('Purchase updated');
        viewPurchase(purchaseId);
    } catch (error) {
        showError(error);
    }
}

async function correctExpiryDialog(purchaseId, itemId, currentExpiry) {
    const answer = await formDialog({
        title: 'Fix expiry date',
        submitText: 'Save expiry',
        fields: [
            { name: 'expiry', label: 'Expiry date', type: 'date', value: currentExpiry, required: true },
            { name: 'reason', label: 'Reason', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    try {
        await apiPut(`/api/purchases/${purchaseId}/items/${itemId}/expiry`,
            { expiryDate: `${answer.expiry}T00:00:00`, reason: answer.reason });
        toast('Expiry date updated');
        viewPurchase(purchaseId);
    } catch (error) {
        showError(error);
    }
}

async function correctCostDialog(purchaseId, itemId, currentCost) {
    const answer = await formDialog({
        title: 'Fix buy price',
        submitText: 'Correct cost',
        intro: 'Enter the correct buy price per purchase unit. Units already sold from this line have their cost and profit restated. This needs a manager\'s approval.',
        fields: [
            { name: 'newBuyPrice', label: `Buy price (now ${formatMoney(currentCost)})`, type: 'number', step: 'any', min: 0, required: true },
            { name: 'reason', label: 'Reason', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    try {
        await apiPost(`/api/purchases/${purchaseId}/items/${itemId}/cost`,
            { newBuyPrice: answer.newBuyPrice, reason: answer.reason });
        toast('Cost corrected');
        viewPurchase(purchaseId);
    } catch (error) {
        showError(error);
    }
}
