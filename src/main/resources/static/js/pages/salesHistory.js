let currentSalesHistoryData = [];
let editingSaleContext = null;
let salesHistoryPage = 0;
let salesHistoryTotalPages = 0;
let salesHistoryTotal = 0;
let salesHistoryTimer = null;
let salesHistoryRequest = 0;
let editSnapshotAtStart = '';

// "2026-11-19T05:41:48.576" -> "2026-11-19 05:41"
function formatSaleDate(value) {
    return value ? String(value).slice(0, 16).replace('T', ' ') : '';
}

function paymentChip(status) {
    const cls = status === 'SETTLED' ? 'chip-success' : 'chip-warning';
    return `<span class="chip ${cls}">${escapeHtml(String(status || '').toLowerCase())}</span>`;
}

// Reversed (cancelled) and corrected sales stay in the history, clearly labelled.
function saleStateChip(sale) {
    if (sale.status === 'REVERSED') return '<span class="chip chip-danger">Reversed</span>';
    if (sale.modified) return '<span class="chip chip-info">Corrected</span>';
    return '';
}

function renderSalesHistory() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Sales History</h1>
            <span class="spacer"></span>
            <input type="month" id="sales-history-month"/>
            <button onclick="loadSalesHistory()">Filter</button>
            <button class="btn-secondary" onclick="clearSalesHistoryFilter()">Show all</button>
            <input type="text" id="sales-history-search" placeholder="Search by sale code or customer..."
                   oninput="filterSalesHistoryTable()" style="width: 300px; margin: 0;"/>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Sale</th>
                    <th>Customer</th>
                    <th class="num">Total</th>
                    <th>Payment</th>
                    <th>Date</th>
                    <th>Status</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="salesHistory-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
        <div id="sales-history-pager" class="page-actions"></div>
    `;

    const now = new Date();
    document.getElementById('sales-history-month').value =
        `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

    loadSalesHistory();
}

async function loadSalesHistory(page = 0) {
    const thisRequest = ++salesHistoryRequest;   // ignore an older, slower response that arrives late
    try {
        const month = document.getElementById('sales-history-month').value;
        const text = document.getElementById('sales-history-search').value.trim();
        const params = new URLSearchParams({ page: page, size: 50 });
        if (month) params.set('month', month);
        if (text) params.set('q', text);
        const result = await apiGet('/api/sales/search?' + params.toString());
        if (thisRequest !== salesHistoryRequest) return;
        salesHistoryPage = result.page;
        salesHistoryTotalPages = result.totalPages;
        salesHistoryTotal = result.totalElements;
        currentSalesHistoryData = result.content;
        renderSalesHistoryRows(result.content);
        renderSalesHistoryPager();
    } catch (error) {
        showError(error);
    }
}

function renderSalesHistoryRows(data) {
    const tbody = document.getElementById('salesHistory-tbody');
    if (data.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No sales found</td></tr>`;
        return;
    }
    tbody.innerHTML = data.map(hist => `
        <tr>
            <td>${escapeHtml(hist.saleCode ?? hist.id)}</td>
            <td>${escapeHtml(hist.customer?.name ?? 'Walk-in')}</td>
            <td class="num">${formatMoney(hist.finalAmount)}</td>
            <td>${paymentChip(hist.paymentStatus)}</td>
            <td>${escapeHtml(formatSaleDate(hist.date))}</td>
            <td>${saleStateChip(hist)}</td>
            <td><button class="btn-small" onclick="viewSale(${hist.id})">View</button></td>
        </tr>
    `).join('');
}

// The search box asks the server, after a short pause so every keystroke isn't a request
function filterSalesHistoryTable() {
    clearTimeout(salesHistoryTimer);
    salesHistoryTimer = setTimeout(() => loadSalesHistory(0), 300);
}

function renderSalesHistoryPager() {
    const pager = document.getElementById('sales-history-pager');
    if (!pager) return;
    if (salesHistoryTotalPages <= 1) {
        pager.innerHTML = `<span class="muted">${salesHistoryTotal} sale${salesHistoryTotal === 1 ? '' : 's'}</span>`;
        return;
    }
    pager.innerHTML = `
        <button class="btn-secondary" ${salesHistoryPage === 0 ? 'disabled' : ''}
                onclick="loadSalesHistory(${salesHistoryPage - 1})">Previous</button>
        <span class="muted">Page ${salesHistoryPage + 1} of ${salesHistoryTotalPages} · ${salesHistoryTotal} sales</span>
        <button class="btn-secondary" ${salesHistoryPage >= salesHistoryTotalPages - 1 ? 'disabled' : ''}
                onclick="loadSalesHistory(${salesHistoryPage + 1})">Next</button>`;
}

function clearSalesHistoryFilter() {
    document.getElementById('sales-history-month').value = '';
    document.getElementById('sales-history-search').value = '';
    loadSalesHistory();
}

async function viewSale(saleId) {
    pageLeaveGuard = null;   // leaving the edit page (cancel, or saved and moved on) ends the guard
    let sale, items;
    try {
        sale = await apiGet(`/api/sales/${saleId}`);
        items = await apiGet(`/api/sale_items/sale/${saleId}`);
    } catch (error) {
        showError(error);
        return;
    }

    const reversed = sale.status === 'REVERSED';

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderSalesHistory()">← Back</button>
            <h1>Sale ${escapeHtml(sale.saleCode)}</h1>
            ${saleStateChip(sale)}
            <span class="spacer"></span>
            ${reversed ? '' : `
                <button onclick="editSaleView(${saleId})">Edit sale</button>
                <button class="btn-danger" onclick="reverseSaleDialog(${saleId})">Reverse sale</button>`}
            <button class="btn-secondary" onclick="printSaleReceipt(${saleId})">Print</button>
        </div>
        ${reversed ? `<div class="banner banner-warning">This sale was reversed. Its stock and any debt were given back. It stays here for the record.</div>` : ''}
        <div class="detail-grid">
            <div><span>Customer</span><strong>${escapeHtml(sale.customer?.name ?? 'Walk-in')}</strong></div>
            <div><span>Date</span><strong>${escapeHtml(formatSaleDate(sale.date))}</strong></div>
            <div><span>Payment</span><strong>${paymentChip(sale.paymentStatus)}</strong></div>
            <div><span>Total</span><strong>${formatMoney(sale.finalAmount)}</strong></div>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Unit</th>
                    <th class="num">Qty</th>
                    <th class="num">Unit price</th>
                    <th class="num">Discount</th>
                    <th class="num">Subtotal</th>
                </tr>
            </thead>
            <tbody>
                ${items.map(item => `
                    <tr>
                        <td>${escapeHtml(item.product.name)}</td>
                        <td>${escapeHtml(item.productUnit?.unitName || item.product.unit)}</td>
                        <td class="num">${item.quantity}</td>
                        <td class="num">${formatMoney(item.unitPrice)}</td>
                        <td class="num">${formatMoney(item.discount)}</td>
                        <td class="num">${formatMoney(item.subtotal)}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

async function reverseSaleDialog(saleId) {
    const answer = await formDialog({
        title: 'Reverse sale',
        danger: true,
        submitText: 'Reverse sale',
        intro: 'This cancels the sale, puts the stock back and removes any debt. It stays in the history as reversed.',
        fields: [
            { name: 'reason', label: 'Reason', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    try {
        const result = await apiPost(`/api/sales/${saleId}/reverse`, { reason: answer.reason });
        const refund = Number(result.refundDue || 0);
        toast(refund > 0 ? `Sale reversed. Refund ${formatMoney(refund)} to the customer.` : 'Sale reversed');
        viewSale(saleId);
    } catch (error) {
        showError(error);
    }
}

async function editSaleView(saleId) {
    let sale, items, cartItems = [];
    try {
        sale = await apiGet(`/api/sales/${saleId}`);
        items = await apiGet(`/api/sale_items/sale/${saleId}`);

        for (const item of items) {
            const units = await apiGet(`/api/product_units/product/${item.product.id}`);
            cartItems.push({
                saleItemId: item.id,
                id: item.product.id,
                code: item.product.code,
                name: item.product.name,
                unit: item.product.unit,
                availableUnits: units,
                selectedUnitId: item.productUnit ? item.productUnit.id : null,
                qty: item.quantity,
                unitPrice: item.unitPrice,
                baseRetailPrice: item.product.priceRetail,
                baseWholesalePrice: item.product.priceWholesale,
                discount: item.discount,
                discountType: 'dollar',
                stock: item.product.stock
            });
        }
    } catch (error) {
        showError(error);
        return;
    }

    editingSaleContext = {
        contextId: 'editingSaleContext',
        saleId: saleId,
        originalDate: sale.date,
        selectedCustomer: sale.customer ? {
            id: sale.customer.id,
            name: sale.customer.name,
            priceTier: sale.customer.priceTier,
            discount: sale.customer.discountPercentage
        } : null,
        cart: cartItems
    };

    // The sale only stores the total discount. Work out the "overall discount" part
    // (what is left after line discounts and the customer discount) so editing doesn't lose it.
    const lineDiscounts = items.reduce((sum, i) => sum + Number(i.discount || 0), 0);
    const customerPct = sale.customer ? Number(sale.customer.discountPercentage || 0) : 0;
    const customerDiscount = (Number(sale.total) - lineDiscounts) * customerPct / 100;
    const overall = Math.max(0, Number(sale.discount) - lineDiscounts - customerDiscount);
    editingSaleContext.derivedOverallDiscount = overall < 0.01 ? 0 : Math.round(overall * 100) / 100;

    renderEditSalePage(sale);
}

// What the person can change on the edit page, as one string, so "changed?" is a simple comparison
function editSaleSnapshot() {
    const overall = document.getElementById('overall-discount');
    const overallType = document.getElementById('overall-discount-type');
    return JSON.stringify({
        lines: editingSaleContext.cart.map(i =>
            [i.id, i.qty, i.unitPrice, i.discount, i.discountType, i.selectedUnitId]),
        overall: overall ? overall.value : null,
        overallType: overallType ? overallType.value : null
    });
}

async function confirmLeaveEdit() {
    if (editSaleSnapshot() === editSnapshotAtStart) return true;
    return confirmDialog({
        title: 'Discard changes',
        message: 'You have unsaved changes to this correction. Leave and lose them?',
        confirmText: 'Discard changes',
        danger: true
    });
}

async function cancelEditSale(saleId) {
    if (!(await confirmLeaveEdit())) return;
    viewSale(saleId);
}

async function renderEditSalePage(sale) {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="cancelEditSale(${sale.id})">← Cancel</button>
            <h1>Correcting sale ${escapeHtml(sale.saleCode)}</h1>
        </div>
        <div class="banner banner-info">
            Saving cancels this sale and creates a corrected one. You'll be asked for a reason.
        </div>
        <div id="sales-container">
            <div id="sales-left">
                <div class="search-wrapper">
                    <input type="text" id="product-search" placeholder="Search product by name or code..."
                           style="width: 100%;"
                           oninput="searchProducts(this.value, 'editingSaleContext')"
                           onkeydown="handleSearchKeydown(event, 'product-search', 'search-results')"
                           autocomplete="off"/>
                    <div id="search-results" class="search-results-dropdown"></div>
                </div>

                <table id="cart-table" class="data-table">
                    <thead>
                        <tr>
                            <th>#</th>
                            <th>Code</th>
                            <th>Product</th>
                            <th>Unit</th>
                            <th class="num">Qty</th>
                            <th class="num">Unit price</th>
                            <th class="num">Discount</th>
                            <th class="num">Subtotal</th>
                            <th></th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody id="cart-tbody">
                        <tr><td colspan="10" id="cart-empty">No items in cart</td></tr>
                    </tbody>
                </table>
            </div>

            <div id="sales-right">
                <div id="customer-section">
                    <label>Customer</label>
                    <input type="text" id="customer-search" value="${escapeHtml(sale.customer?.name || 'Walk-in')}" disabled style="width: 100%;"/>
                </div>

                <div id="date-section">
                    <label>Date</label>
                    <input type="text" id="sale-date" value="${escapeHtml(formatSaleDate(sale.date))}" readonly style="width: 100%;"/>
                </div>

                <div id="summary-section">
                    <div class="summary-row"><span>Subtotal</span><span id="summary-subtotal">0</span></div>
                    <div class="summary-row"><span>Item + customer discount</span><span id="summary-discount">0</span></div>
                    <div class="summary-row">
                        <span>Overall discount</span>
                        <span>
                            <input type="number" id="overall-discount" value="${editingSaleContext.derivedOverallDiscount}" min="0"
                                   style="width:110px; text-align:right;" onchange="renderCart(editingSaleContext)"/>
                            <select id="overall-discount-type" onchange="renderCart(editingSaleContext)">
                                <option value="dollar">Rp</option>
                                <option value="percent">%</option>
                            </select>
                        </span>
                    </div>
                    <div class="summary-row"><span>Tax</span><span id="summary-tax">0</span></div>
                    <div class="summary-row total-row"><span>Total</span><span id="summary-total">0</span></div>
                </div>

                <div id="sales-actions" style="display:flex; gap:8px; flex-wrap:wrap;">
                    <button class="btn-secondary" onclick="printSaleReceipt(${sale.id})">Print</button>
                    <button onclick="saveEditedSale()" style="flex:1;">Save correction</button>
                </div>
            </div>
        </div>
    `;

    await loadShopSettings();
    renderCart(editingSaleContext);
    editSnapshotAtStart = editSaleSnapshot();
    pageLeaveGuard = confirmLeaveEdit;
}

async function saveEditedSale() {
    const saleId = editingSaleContext.saleId;

    if (editingSaleContext.cart.length === 0) {
        toast('A sale needs at least one line. To cancel the whole sale, use Reverse sale.', 'warning');
        return;
    }

    let sale;
    try {
        sale = await apiGet(`/api/sales/${saleId}`);
    } catch (error) {
        showError(error);
        return;
    }

    const t = computeTotals(editingSaleContext);

    const answer = await formDialog({
        title: 'Save correction',
        submitText: 'Save correction',
        intro: `The corrected total will be ${formatMoney(t.finalAmount)}.`,
        fields: [
            { name: 'reason', label: 'Why is this sale being corrected?', type: 'textarea', required: true }
        ]
    });
    if (!answer) return;

    const items = editingSaleContext.cart.map(item => ({
        product: { id: item.id },
        productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
        quantity: item.qty,
        unitPrice: item.unitPrice,
        discount: lineDiscountAmount(item)
    }));

    const payload = {
        saleId: saleId,
        reason: answer.reason,
        updatedSale: {
            discount: t.itemDiscount + t.customerDiscount + t.overallDiscount,
            tax: t.tax,
            paymentStatus: sale.paymentStatus,
            paymentTerm: sale.paymentTerm
        },
        overallDiscount: t.overallDiscount,
        items: items
    };

    try {
        const result = await postWithSellAnyway('/api/sales/edit', payload);
        const balance = Number(result.balance);
        const note = balance > 0 ? `Customer owes ${formatMoney(balance)} more.`
            : balance < 0 ? `Refund ${formatMoney(-balance)} to the customer.`
                : 'No money difference.';
        toast(`Sale corrected. New sale ${result.newSaleCode}. ${note}`, 'success', 7000);
        viewSale(result.newSaleId);
    } catch (error) {
        showError(error);
    }
}

async function printSaleReceipt(saleId) {
    try {
        const sale = await apiGet(`/api/sales/${saleId}`);
        const saleItems = await apiGet(`/api/sale_items/sale/${saleId}`);
        const items = saleItems.map(item => ({
            name: item.product.name,
            qty: item.quantity,
            unit: item.productUnit?.unitName || item.product.unit,
            discount: item.discount,
            subtotal: item.subtotal
        }));

        renderAndPrintReceipt(
            sale.customer?.name || 'Walk-in',
            new Date(sale.date).toLocaleString(),
            items,
            sale.finalAmount
        );
    } catch (error) {
        showError(error);
    }
}