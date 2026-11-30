let purchaseCart = [];
let selectedSupplier = null;
let purchaseSupplierCache = [];
let purchaseProductCache = [];
let purchasePrefill = null;
let purchaseRequestKey = null;
let purchaseInFlight = false;

function todayDateString() {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

// Local time without a time zone, which is what the server expects ("2026-11-28T15:30:00")
function localIsoNow() {
    const d = new Date();
    const pad = n => String(n).padStart(2, '0');
    return `${todayDateString()}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

function round2(n) {
    return Math.round((Number(n) + Number.EPSILON) * 100) / 100;
}

// A random key per sale/purchase attempt. The server uses it to ignore a repeat of the same request.
// (crypto.randomUUID only exists on https/localhost, and the shop PC may be plain http.)
function newRequestKey() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    return Date.now().toString(36) + Math.random().toString(36).slice(2) + Math.random().toString(36).slice(2);
}

// One cart line: the price after the supplier's discount, and the line subtotal (tax is an amount, not a percentage)
function purchaseLineAmounts(item) {
    const discountAmount = item.discountType === 'percent'
        ? item.basePrice * (item.supplierDiscount / 100)
        : item.supplierDiscount;
    const buyPrice = round2(Math.max(0, item.basePrice - discountAmount));
    const subtotal = round2(item.qty * buyPrice + item.tax);
    return { buyPrice, subtotal };
}

function renderPurchases() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Purchases</h1>
            <span class="spacer"></span>
            <button class="btn-secondary" onclick="renderPurchaseHistory()">Purchase History</button>
        </div>
        <div id="purchases-container">
            <div id="purchases-left">
                <div class="search-wrapper">
                    <input type="text" id="purchase-product-search" placeholder="Search product by name or code..."
                           style="width: 100%;"
                           oninput="searchPurchaseProducts(this.value)"
                           onkeydown="handleSearchKeydown(event, 'purchase-product-search', 'purchase-search-results')"
                           autocomplete="off"/>
                    <div id="purchase-search-results" class="search-results-dropdown"></div>
                </div>

                <table id="purchase-cart-table" class="data-table">
                    <thead>
                        <tr>
                            <th>Product</th>
                            <th>Unit</th>
                            <th class="num">Qty</th>
                            <th class="num">Base price</th>
                            <th>Discount</th>
                            <th class="num">Buy price</th>
                            <th class="num">Tax</th>
                            <th>Expiry</th>
                            <th class="num">Subtotal</th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody id="purchase-cart-tbody">
                        <tr><td colspan="10">No items</td></tr>
                    </tbody>
                </table>
            </div>

            <div id="purchases-right">
                <label>Supplier</label>
                <div class="search-wrapper">
                    <input type="text" id="supplier-search" placeholder="Search supplier..."
                           style="width: 100%;"
                           oninput="searchSuppliers(this.value)"
                           onkeydown="handleSearchKeydown(event, 'supplier-search', 'supplier-results')"
                           autocomplete="off"/>
                    <div id="supplier-results" class="search-results-dropdown"></div>
                </div>
                <div id="selected-supplier"></div>

                <label>Date</label>
                <input type="date" id="purchase-date" style="width: 100%;" max="${todayDateString()}"/>

                <div id="purchase-summary" style="margin-top: 16px;">
                    <div class="summary-row"><span>Items</span><span id="purchase-item-count">0</span></div>
                    <div class="summary-row"><span>Tax</span><span id="purchase-tax">0</span></div>
                    <div class="summary-row total-row"><span>Total</span><span id="purchase-total">0</span></div>
                </div>

                <div style="display:flex; gap:8px; flex-wrap:wrap; margin-top: 12px;">
                    <button class="btn-secondary" onclick="clearPurchase()">Clear</button>
                    <button onclick="savePurchase()">Save purchase</button>
                </div>
            </div>
        </div>
    `;

    document.getElementById('purchase-date').value = todayDateString();
    // keep a half-finished purchase when the user navigates away and back
    if (selectedSupplier) showSelectedSupplier();
    renderPurchaseCart();
    applyPurchasePrefill();
}

async function searchSuppliers(query) {
    const resultsDiv = document.getElementById('supplier-results');
    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }
    try {
        purchaseSupplierCache = await apiGet('/api/suppliers');
    } catch (error) {
        showError(error);
        return;
    }
    const q = query.toLowerCase();
    const filtered = purchaseSupplierCache.filter(s => s.name && s.name.toLowerCase().includes(q));

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No suppliers found</div>`;
        return;
    }
    resultsDiv.innerHTML = filtered.map(s => `
        <div class="search-result-item" onclick="selectSupplier(${s.id})">
            <span class="result-name">${escapeHtml(s.name)}</span>
        </div>
    `).join('');
}

function selectSupplier(id) {
    const supplier = purchaseSupplierCache.find(s => s.id === id);
    if (!supplier) return;
    selectedSupplier = { id: supplier.id, name: supplier.name };
    document.getElementById('supplier-results').innerHTML = '';
    showSelectedSupplier();
}

function showSelectedSupplier() {
    const input = document.getElementById('supplier-search');
    input.value = selectedSupplier.name;
    input.disabled = true;
    document.getElementById('selected-supplier').innerHTML = `
        <small>${escapeHtml(selectedSupplier.name)}</small>
        <button class="btn-small btn-secondary" onclick="clearSupplier()">Change</button>
    `;
}

async function clearSupplier() {
    if (purchaseCart.length > 0) {
        const ok = await confirmDialog({
            title: 'Change supplier?',
            message: 'Changing the supplier will clear the items on this purchase.',
            confirmText: 'Change supplier'
        });
        if (!ok) return;
        purchaseCart = [];
        renderPurchaseCart();
    }
    selectedSupplier = null;
    const input = document.getElementById('supplier-search');
    input.value = '';
    input.disabled = false;
    document.getElementById('selected-supplier').innerHTML = '';
}

async function searchPurchaseProducts(query) {
    const resultsDiv = document.getElementById('purchase-search-results');

    if (!selectedSupplier) {
        resultsDiv.innerHTML = `<div class="search-no-results">Please select a supplier first</div>`;
        return;
    }
    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }
    try {
        purchaseProductCache = await apiGet('/api/products');
    } catch (error) {
        showError(error);
        return;
    }
    const q = query.toLowerCase();
    const filtered = purchaseProductCache.filter(p =>
        p.name.toLowerCase().includes(q) || (p.code && p.code.toLowerCase().includes(q)));

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No products found</div>`;
        return;
    }
    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="addToPurchaseCart(${p.id})">
            <span class="result-code">${escapeHtml(p.code)}</span>
            <span class="result-name">${escapeHtml(p.name)}</span>
        </div>
    `).join('');
}

async function addToPurchaseCart(productId) {
    const product = purchaseProductCache.find(p => p.id === productId);
    if (!product) return;

    const existing = purchaseCart.find(item => item.id === productId && !item.selectedUnitId);
    if (existing) {
        existing.qty += 1;
    } else {
        let units = [];
        try {
            units = await apiGet(`/api/product_units/product/${productId}`);
        } catch (error) {
            showError(error);
            return;
        }
        purchaseCart.push({
            id: product.id,
            code: product.code,
            name: product.name,
            baseUnit: product.unit,
            availableUnits: units,
            selectedUnitId: null,
            qty: 1,
            basePrice: 0,
            supplierDiscount: 0,
            discountType: 'dollar',
            tax: 0,
            expiryDate: ''
        });
    }

    document.getElementById('purchase-search-results').innerHTML = '';
    document.getElementById('purchase-product-search').value = '';
    renderPurchaseCart();
}

function renderPurchaseCart() {
    const tbody = document.getElementById('purchase-cart-tbody');
    if (!tbody) return;

    if (purchaseCart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="10">No items</td></tr>`;
        document.getElementById('purchase-item-count').textContent = '0';
        document.getElementById('purchase-tax').textContent = '0';
        document.getElementById('purchase-total').textContent = '0';
        return;
    }

    let total = 0;
    let taxTotal = 0;
    tbody.innerHTML = purchaseCart.map((item, index) => {
        const { buyPrice, subtotal } = purchaseLineAmounts(item);
        total += subtotal;
        taxTotal += item.tax;
        const missingExpiry = !item.expiryDate;

        return `
        <tr>
            <td>${escapeHtml(item.name)}<br><small class="muted">${escapeHtml(item.code)}</small></td>
            <td>
                <select onchange="updatePurchaseItem(${index}, 'selectedUnitId', this.value)">
                    <option value="" ${!item.selectedUnitId ? 'selected' : ''}>${escapeHtml(item.baseUnit || 'base')}</option>
                    ${item.availableUnits.map(u => `
                        <option value="${u.id}" ${item.selectedUnitId === u.id ? 'selected' : ''}>${escapeHtml(u.unitName)}</option>
                    `).join('')}
                </select>
            </td>
            <td class="num"><input type="number" value="${item.qty}" min="1" style="width:70px"
                   onchange="updatePurchaseItem(${index}, 'qty', this.value)"/></td>
            <td class="num"><input type="number" value="${item.basePrice}" min="0" style="width:110px"
                   onchange="updatePurchaseItem(${index}, 'basePrice', this.value)"/></td>
            <td>
                <input type="number" value="${item.supplierDiscount}" min="0" style="width:80px"
                       onchange="updatePurchaseItem(${index}, 'supplierDiscount', this.value)"/>
                <select onchange="updatePurchaseItem(${index}, 'discountType', this.value)">
                    <option value="dollar" ${item.discountType === 'dollar' ? 'selected' : ''}>Rp</option>
                    <option value="percent" ${item.discountType === 'percent' ? 'selected' : ''}>%</option>
                </select>
            </td>
            <td class="num">${formatMoney(buyPrice)}</td>
            <td class="num"><input type="number" value="${item.tax}" min="0" style="width:90px"
                   onchange="updatePurchaseItem(${index}, 'tax', this.value)"/></td>
            <td><input type="date" value="${escapeHtml(item.expiryDate)}" ${missingExpiry ? 'class="input-warn"' : ''}
                   onchange="updatePurchaseItem(${index}, 'expiryDate', this.value)"/></td>
            <td class="num">${formatMoney(subtotal)}</td>
            <td><button class="btn-small btn-secondary" title="Remove" onclick="removeFromPurchaseCart(${index})">✕</button></td>
        </tr>`;
    }).join('');

    document.getElementById('purchase-item-count').textContent = String(purchaseCart.length);
    document.getElementById('purchase-tax').textContent = formatMoney(taxTotal);
    document.getElementById('purchase-total').textContent = formatMoney(total);
}

function updatePurchaseItem(index, field, value) {
    const item = purchaseCart[index];
    if (!item) return;
    if (field === 'selectedUnitId') {
        item.selectedUnitId = value ? parseInt(value, 10) : null;
    } else if (field === 'qty') {
        item.qty = Math.max(1, parseInt(value, 10) || 1);
    } else if (['basePrice', 'supplierDiscount', 'tax'].includes(field)) {
        item[field] = Math.max(0, parseFloat(value) || 0);
    } else {
        item[field] = value;
    }
    renderPurchaseCart();
}

function removeFromPurchaseCart(index) {
    purchaseCart.splice(index, 1);
    renderPurchaseCart();
}

function resetPurchase() {
    purchaseRequestKey = null;
    purchaseCart = [];
    selectedSupplier = null;
    const input = document.getElementById('supplier-search');
    input.value = '';
    input.disabled = false;
    document.getElementById('selected-supplier').innerHTML = '';
    document.getElementById('purchase-date').value = todayDateString();
    renderPurchaseCart();
}

async function clearPurchase() {
    if (purchaseCart.length > 0 || selectedSupplier) {
        const ok = await confirmDialog({
            title: 'Clear this purchase?',
            message: 'The items and supplier on this screen will be removed.',
            confirmText: 'Clear',
            danger: true
        });
        if (!ok) return;
    }
    resetPurchase();
}

async function savePurchaseInner() {
    if (!selectedSupplier) {
        toast('Please select a supplier', 'warning');
        return;
    }
    if (purchaseCart.length === 0) {
        toast('Add at least one item', 'warning');
        return;
    }
    for (const item of purchaseCart) {
        if (purchaseLineAmounts(item).buyPrice <= 0) {
            toast(`Enter a price for ${item.name}`, 'warning');
            return;
        }
    }

    const noExpiry = purchaseCart.filter(item => !item.expiryDate);
    if (noExpiry.length > 0) {
        const ok = await confirmDialog({
            title: 'Missing expiry dates',
            message: `${noExpiry.length} item${noExpiry.length > 1 ? 's have' : ' has'} no expiry date, so ` +
                `${noExpiry.length > 1 ? 'they' : 'it'} won't appear in the near-expiry warnings. Save anyway?`,
            confirmText: 'Save anyway'
        });
        if (!ok) return;
    }

    const dateValue = document.getElementById('purchase-date').value || todayDateString();
    const total = round2(purchaseCart.reduce((sum, item) => sum + purchaseLineAmounts(item).subtotal, 0));

    const payload = {
        purchase: {
            supplier: { id: selectedSupplier.id },
            totalAmount: total,
            // today keeps the real time; an earlier day (an older invoice) is stamped midday
            date: dateValue === todayDateString() ? localIsoNow() : `${dateValue}T12:00:00`,
            idempotencyKey: (purchaseRequestKey = purchaseRequestKey || newRequestKey())
        },
        items: purchaseCart.map(item => {
            const { buyPrice, subtotal } = purchaseLineAmounts(item);
            return {
                product: { id: item.id },
                productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
                quantity: item.qty,
                basePrice: item.basePrice,
                supplierDiscount: item.supplierDiscount,
                discountType: item.discountType,
                buyPrice: buyPrice,
                tax: item.tax,
                subtotal: subtotal,
                expiryDate: item.expiryDate ? item.expiryDate + 'T00:00:00' : null
            };
        })
    };

    try {
        await apiPost('/api/purchases/complete', payload);
        toast('Purchase saved');
        resetPurchase();
    } catch (error) {
        showError(error);
    }
}

async function savePurchase() {
    if (purchaseInFlight) return;      // a second click while the first is still going does nothing
    purchaseInFlight = true;
    try { await savePurchaseInner(); } finally { purchaseInFlight = false; }
}

// Opened from "Missing Purchases": add that product with at least the units already sold
async function applyPurchasePrefill() {
    if (!purchasePrefill) return;
    const { productId, quantity } = purchasePrefill;
    purchasePrefill = null;
    try {
        purchaseProductCache = await apiGet('/api/products');
    } catch (error) {
        showError(error);
        return;
    }
    await addToPurchaseCart(productId);
    const item = purchaseCart.find(i => i.id === productId);
    if (item) {
        item.qty = Math.max(item.qty, quantity);
        renderPurchaseCart();
    }
    toast('Product added. Choose the supplier, then enter the price and expiry.', 'info');
}
