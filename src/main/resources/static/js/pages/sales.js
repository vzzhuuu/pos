let shopTaxPercentage = 0;
let customerResultsCache = new Map();   // search results, so buttons only need the id
let productResultsCache = new Map();
let saleInFlight = false;

// "15,000" -> 15000 (inputs show grouped numbers so big IDR amounts stay readable)
function parseNumber(text) {
    const n = parseFloat(String(text ?? '').replace(/,/g, ''));
    return Number.isNaN(n) ? 0 : n;
}

// Number for an input box: grouped, no forced decimals
function inputNumber(value) {
    return Number(value || 0).toLocaleString('en-US', { maximumFractionDigits: 2 });
}

function lineDiscountAmount(item) {
    return item.discountType === 'percent'
        ? (item.qty * item.unitPrice) * (item.discount / 100)
        : item.discount;
}

// The one place that works out the money for a cart (screen, payload and receipt all use it).
// The server recalculates everything again when the sale is saved.
function computeTotals(context) {
    const cart = context.cart;
    const subtotal = cart.reduce((sum, item) => sum + item.qty * item.unitPrice, 0);
    const itemDiscount = cart.reduce((sum, item) => sum + lineDiscountAmount(item), 0);
    const customerDiscount = context.selectedCustomer
        ? (subtotal - itemDiscount) * context.selectedCustomer.discount / 100 : 0;
    const afterTwoLayers = subtotal - itemDiscount - customerDiscount;

    const overallInput = document.getElementById('overall-discount');
    const overallType = document.getElementById('overall-discount-type');
    let overallDiscount = 0;
    if (overallInput && overallType) {
        const raw = parseNumber(overallInput.value);
        overallDiscount = overallType.value === 'percent' ? afterTwoLayers * (raw / 100) : raw;
    }

    const afterAll = afterTwoLayers - overallDiscount;
    const tax = afterAll * (shopTaxPercentage / 100);
    return { subtotal, itemDiscount, customerDiscount, overallDiscount, tax, finalAmount: afterAll + tax };
}

async function renderSales() {
    const activeTab = getActiveTab();

    document.getElementById('main-content').innerHTML = `
        <div id="sales-tabs">
            ${openSales.map(tab => `
                <button class="${tab.id === activeTabId ? 'tab-active' : ''}" onclick="switchTab('${tab.id}')">
                    ${escapeHtml(tab.label)} ${tab.selectedCustomer ? '(' + escapeHtml(tab.selectedCustomer.name) + ')' : ''}
                    <span onclick="event.stopPropagation(); closeTab('${tab.id}')">✕</span>
                </button>
            `).join('')}
            <button onclick="createNewTab()">+ New sale</button>
        </div>

        <div id="sales-container">
            <div id="sales-left">
                <div class="search-wrapper">
                    <input type="text" id="product-search" placeholder="Search product by name or code..."
                           style="width: 100%;"
                           oninput="searchProducts(this.value, '')"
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
                    <div class="search-wrapper">
                        <input type="text" id="customer-search" placeholder="Search customer..."
                               style="width: 100%;"
                               oninput="searchCustomers(this.value)"
                               onkeydown="handleSearchKeydown(event, 'customer-search', 'customer-results')"
                               autocomplete="off"/>
                        <div id="customer-results" class="search-results-dropdown"></div>
                    </div>
                    <div id="selected-customer"></div>
                </div>

                <div id="date-section">
                    <label>Date</label>
                    <input type="text" id="sale-date" readonly style="width: 100%;"/>
                </div>

                <div id="summary-section">
                    <div class="summary-row"><span>Subtotal</span><span id="summary-subtotal">0</span></div>
                    <div class="summary-row"><span>Item + customer discount</span><span id="summary-discount">0</span></div>
                    <div class="summary-row">
                        <span>Overall discount</span>
                        <span>
                            <input type="number" id="overall-discount" value="0" min="0" style="width:110px; text-align:right;"
                                   onchange="renderCart()"
                                   onblur="this.value = formatDiscount(this.value); renderCart();"/>
                            <select id="overall-discount-type" onchange="renderCart()">
                                <option value="dollar">Rp</option>
                                <option value="percent">%</option>
                            </select>
                        </span>
                    </div>
                    <div class="summary-row"><span>Tax</span><span id="summary-tax">0</span></div>
                    <div class="summary-row total-row"><span>Total</span><span id="summary-total">0</span></div>
                </div>

                <div id="sales-actions" style="display:flex; gap:8px; flex-wrap:wrap;">
                    <button class="btn-secondary" onclick="confirmClearSale()">Clear</button>
                    <button class="btn-secondary" onclick="printReceipt()">Print</button>
                    <button onclick="saveSale()" style="flex:1;">Complete sale</button>
                </div>
            </div>
        </div>
    `;

    // Set today's date
    document.getElementById('sale-date').value = new Date().toLocaleDateString();

    if (activeTab.selectedCustomer) {
        document.getElementById('customer-search').value = activeTab.selectedCustomer.name;
        document.getElementById('customer-search').disabled = true;
        document.getElementById('selected-customer').innerHTML = `
            <small>${escapeHtml(activeTab.selectedCustomer.priceTier)} · ${activeTab.selectedCustomer.discount}% discount</small>
            <button class="btn-small btn-secondary" onclick="clearCustomer()">Change</button>
        `;
    }

    await loadShopSettings();
    renderCart();
}

async function searchCustomers(query) {
    const resultsDiv = document.getElementById('customer-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }

    try {
        const customers = await apiGet('/api/customers');
        const filtered = customers.filter(c =>
            (c.name && c.name.toLowerCase().includes(query.toLowerCase())) ||
            (c.phone && c.phone.toLowerCase().includes(query.toLowerCase()))
        );
        customerResultsCache = new Map(filtered.map(c => [c.id, c]));

        if (filtered.length === 0) {
            resultsDiv.innerHTML = `<div class="search-no-results">No customers found</div>`;
            return;
        }

        resultsDiv.innerHTML = filtered.map(c => `
            <div class="search-result-item" onclick="selectCustomer(${c.id})">
                <span class="result-name">${escapeHtml(c.name)}</span>
                <span class="result-code">${escapeHtml(c.priceTier)}</span>
            </div>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

function selectCustomer(id) {
    const c = customerResultsCache.get(id);
    if (!c) return;
    const activeTab = getActiveTab();
    activeTab.selectedCustomer = { id: c.id, name: c.name, priceTier: c.priceTier, discount: c.discountPercentage };
    document.getElementById('customer-results').innerHTML = '';
    document.getElementById('customer-search').value = c.name;
    document.getElementById('customer-search').disabled = true;
    document.getElementById('selected-customer').innerHTML = `
        <small>${escapeHtml(c.priceTier)} · ${c.discountPercentage}% discount</small>
        <button class="btn-small btn-secondary" onclick="clearCustomer()">Change</button>
    `;
    saveSalesState();
    renderCart();
}

async function clearCustomer() {
    const activeTab = getActiveTab();
    if (activeTab.cart.length > 0) {
        const ok = await confirmDialog({
            title: 'Change customer',
            message: 'Changing the customer will clear the cart. Continue?',
            confirmText: 'Clear cart and change'
        });
        if (!ok) return;
        activeTab.cart = [];
        renderCart();
    }
    activeTab.selectedCustomer = null;
    document.getElementById('customer-search').value = '';
    document.getElementById('customer-search').disabled = false;
    document.getElementById('selected-customer').innerHTML = '';
    saveSalesState();
}

async function searchProducts(query, contextId) {
    const context = getContextById(contextId);

    if (!context.selectedCustomer) {
        document.getElementById('search-results').innerHTML =
            `<div class="search-no-results">Please select a customer first</div>`;
        return;
    }

    const resultsDiv = document.getElementById('search-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }

    try {
        const products = await apiGet('/api/products');
        const filtered = products.filter(p =>
                p.available && (
                    p.name.toLowerCase().includes(query.toLowerCase()) ||
                    (p.code && p.code.toLowerCase().includes(query.toLowerCase()))
                )
        );
        productResultsCache = new Map(filtered.map(p => [p.id, p]));

        if (filtered.length === 0) {
            resultsDiv.innerHTML = `<div class="search-no-results">No products found</div>`;
            return;
        }

        resultsDiv.innerHTML = filtered.map(p => `
            <div class="search-result-item" onclick="addToCart(${p.id}, '${contextId || ''}')">
                <span class="result-code">${escapeHtml(p.code)}</span>
                <span class="result-name">${escapeHtml(p.name)}</span>
                <span class="result-stock">Stock: ${p.stock}</span>
            </div>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

async function addToCart(id, contextId) {
    const p = productResultsCache.get(id);
    if (!p) return;
    const context = getContextById(contextId);
    const existing = context.cart.find(item => item.id === id);
    const price = context.selectedCustomer.priceTier === 'WHOLESALE' ? p.priceWholesale : p.priceRetail;

    try {
        if (existing) {
            existing.qty += 1;
        } else {
            const units = await apiGet(`/api/product_units/product/${id}`);
            let nextExpiry = null;
            try {
                const info = await apiGet(`/api/stock/next-expiry?productId=${id}`);
                nextExpiry = info.expiryDate;
                await loadNearExpiryDays();
            } catch (ignored) {
                // the warning is a bonus: a failure here must never stop a sale
            }
            context.cart.push({
                id, code: p.code, name: p.name,
                unit: p.unit,
                availableUnits: units,
                selectedUnitId: null,
                qty: 1,
                unitPrice: price,
                baseRetailPrice: p.priceRetail,
                baseWholesalePrice: p.priceWholesale,
                discount: 0,
                discountType: 'dollar',
                stock: p.stock,
                nextExpiry
            });
        }
    } catch (error) {
        showError(error);
        return;
    }

    document.getElementById('search-results').innerHTML = '';
    document.getElementById('product-search').value = '';
    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function renderCart(context) {
    context = context || getActiveTab();
    const cart = context.cart;
    const tbody = document.getElementById('cart-tbody');
    const ctx = context.contextId || '';

    if (cart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="10" id="cart-empty">No items in cart</td></tr>`;
        updateSummary(context);
        return;
    }

    tbody.innerHTML = cart.map((item, index) => {
        const itemSubtotal = (item.qty * item.unitPrice) - lineDiscountAmount(item);
        const short = item.qty > item.stock;
        const expiryNotice = nearExpiryNotice(item.nextExpiry);

        return `
        <tr>
            <td>${index + 1}</td>
            <td>${escapeHtml(item.code)}</td>
            <td>
                ${escapeHtml(item.name)}
                ${short ? `<br><span class="chip chip-warning">${item.stock <= 0 ? 'Out of stock' : 'Only ' + item.stock + ' in stock'}</span>` : ''}
                ${expiryNotice ? '<br>' + expiryNotice : ''}
            </td>
            <td>
                <select onchange="changeUnit(${index}, this.value, '${ctx}')">
                    <option value="" ${!item.selectedUnitId ? 'selected' : ''}>${escapeHtml(item.unit)} (base)</option>
                    ${item.availableUnits.map(u => `
                        <option value="${u.id}" ${item.selectedUnitId == u.id ? 'selected' : ''}>${escapeHtml(u.unitName)}</option>
                    `).join('')}
                </select>
            </td>
            <td class="num"><input type="text" inputmode="numeric" class="cart-input cart-qty" value="${item.qty}"
                       onchange="updateCartItem(${index}, 'qty', this.value, '${ctx}')"/></td>
            <td class="num"><input type="text" inputmode="decimal" class="cart-input cart-price" value="${inputNumber(item.unitPrice)}"
                       onchange="updateCartItem(${index}, 'unitPrice', this.value, '${ctx}')"/></td>
            <td class="num">
                <div class="cart-discount-cell">
                    <input type="text" inputmode="decimal" class="cart-input cart-discount" value="${inputNumber(item.discount)}"
                           onchange="updateCartItem(${index}, 'discount', this.value, '${ctx}')"/>
                    <select onchange="updateCartItem(${index}, 'discountType', this.value, '${ctx}')">
                        <option value="dollar" ${item.discountType === 'dollar' ? 'selected' : ''}>Rp</option>
                        <option value="percent" ${item.discountType === 'percent' ? 'selected' : ''}>%</option>
                    </select>
                </div>
            </td>
            <td class="num">${formatMoney(itemSubtotal)}</td>
            <td><button class="btn-small btn-secondary" onclick="showPriceHistory(${item.id}, '${ctx}')">History</button></td>
            <td><button class="btn-small btn-danger" onclick="removeFromCart(${index}, '${ctx}')">✕</button></td>
        </tr>
        `;
    }).join('');

    updateSummary(context);
}

async function changeUnit(index, unitId, contextId) {
    const context = getContextById(contextId);
    const item = context.cart[index];

    if (!unitId) {
        item.selectedUnitId = null;
        item.unitPrice = context.selectedCustomer.priceTier === 'WHOLESALE' ? item.baseWholesalePrice : item.baseRetailPrice;
    } else {
        const unit = item.availableUnits.find(u => u.id == unitId);
        item.selectedUnitId = unit.id;

        if (unit.overridePrice != null) {
            item.unitPrice = unit.overridePrice;
        } else {
            const basePrice = context.selectedCustomer.priceTier === 'WHOLESALE' ? item.baseWholesalePrice : item.baseRetailPrice;
            item.unitPrice = basePrice * unit.conversionFactor;
        }
    }

    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function updateCartItem(index, field, value, contextId) {
    const context = getContextById(contextId);
    const item = context.cart[index];

    if (field === 'qty') {
        item.qty = Math.max(1, parseInt(String(value).replace(/,/g, ''), 10) || 1);
    } else if (field === 'unitPrice' || field === 'discount') {
        item[field] = Math.max(0, parseNumber(value));
    } else {
        item[field] = value;
    }

    // Selling more than the stock is allowed here; the cart shows a warning and the
    // "sell anyway" step (reason + approval) happens when the sale is completed.
    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function removeFromCart(index, contextId) {
    const context = getContextById(contextId);
    context.cart.splice(index, 1);
    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function updateSummary(context) {
    context = context || getActiveTab();
    const t = computeTotals(context);

    document.getElementById('summary-subtotal').textContent = formatMoney(t.subtotal);
    document.getElementById('summary-discount').textContent = formatMoney(t.itemDiscount + t.customerDiscount);
    document.getElementById('summary-tax').textContent = formatMoney(t.tax);
    document.getElementById('summary-total').textContent = formatMoney(t.finalAmount);
}

async function confirmClearSale() {
    const activeTab = getActiveTab();
    if (activeTab.cart.length > 0) {
        const n = activeTab.cart.length;
        const ok = await confirmDialog({
            title: 'Clear sale',
            message: `Remove ${n} item${n === 1 ? '' : 's'} from this sale and start over?`,
            confirmText: 'Clear sale',
            danger: true
        });
        if (!ok) return;
    }
    clearSale();
}

function clearSale() {
    const activeTab = getActiveTab();
    activeTab.cart = [];
    activeTab.requestKey = null;
    activeTab.selectedCustomer = null;
    document.getElementById('customer-search').value = '';
    document.getElementById('customer-search').disabled = false;
    document.getElementById('selected-customer').innerHTML = '';
    saveSalesState();
    renderCart();
}

// Posts a sale (or an edited sale) to `url`. If the server says there isn't enough stock, asks for a reason
// and tries again as "sell anyway". Missing approvals are handled by the PIN dialog inside apiPost.
async function postWithSellAnyway(url, payload) {
    try {
        return await apiPost(url, payload);
    } catch (error) {
        if (!(error.message || '').startsWith('Not enough stock')) throw error;

        const answer = await formDialog({
            title: 'Not enough stock',
            intro: error.message + '. You can sell anyway; the cost of the missing units is filled in when the purchase is entered.',
            submitText: 'Sell anyway',
            danger: true,
            fields: [
                {
                    name: 'reason', label: 'Reason', type: 'select', value: 'Purchase not entered yet',
                    options: [
                        { value: 'Purchase not entered yet', label: 'Purchase not entered yet' },
                        { value: 'Stock count is wrong', label: 'Stock count is wrong' },
                        { value: 'Other', label: 'Other' }
                    ]
                },
                { name: 'note', label: 'Details (optional)', type: 'text' }
            ]
        });
        if (!answer) throw new ApiError('Cancelled', 400, 'CANCELLED');

        const reason = answer.note ? `${answer.reason}: ${answer.note}` : answer.reason;
        return apiPost(url, { ...payload, allowNegativeStock: true, negativeStockReason: reason });    }
}

async function postSale(payload) {
    return postWithSellAnyway('/api/sales/complete', payload);
}

async function saveSale() {
    if (saleInFlight) return;
    saleInFlight = true;
    try { await saveSaleInner(); } finally { saleInFlight = false; }
}

async function saveSaleInner() {
    const activeTab = getActiveTab();

    if (activeTab.cart.length === 0) {
        toast('The cart is empty', 'warning');
        return;
    }

    const t = computeTotals(activeTab);

    const answer = await formDialog({
        title: 'Complete sale',
        intro: `Total to pay: ${formatMoney(t.finalAmount)}`,
        submitText: 'Complete sale',
        fields: [
            {
                name: 'payment', label: 'Payment', type: 'select', value: 'PAID',
                options: [
                    { value: 'PAID', label: 'Paid now' },
                    { value: 'COD', label: 'Pay later: cash on delivery (COD)' },
                    { value: 'WEEKLY', label: 'Pay later: weekly' },
                    { value: 'MONTHLY', label: 'Pay later: monthly' }
                ]
            }
        ]
    });
    if (!answer) return;

    const paid = answer.payment === 'PAID';

    const payload = {
        sale: {
            customer: activeTab.selectedCustomer ? { id: activeTab.selectedCustomer.id } : null,
            total: t.subtotal,
            discount: t.itemDiscount + t.customerDiscount + t.overallDiscount,
            tax: t.tax,
            finalAmount: t.finalAmount,
            paymentStatus: paid ? 'SETTLED' : 'PENDING',
            paymentTerm: paid ? 'COD' : answer.payment,
            idempotencyKey: (activeTab.requestKey = activeTab.requestKey || newRequestKey())
        },
        overallDiscount: t.overallDiscount,
        items: activeTab.cart.map(item => {
            const discountAmount = lineDiscountAmount(item);
            return {
                product: { id: item.id },
                productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
                quantity: item.qty,
                unitPrice: item.unitPrice,
                discount: discountAmount,
                subtotal: (item.qty * item.unitPrice) - discountAmount
            };
        })
    };

    try {
        await postSale(payload);
        toast('Sale completed');
        clearSale();
    } catch (error) {
        showError(error);
    }
}

async function showPriceHistory(productId) {
    const activeTab = getActiveTab();
    let history;
    try {
        history = await apiGet(`/api/reports/price-history?productId=${productId}&customerId=${activeTab.selectedCustomer.id}`);
    } catch (error) {
        showError(error);
        return;
    }

    let overlay = document.getElementById(`price-history-overlay`);
    if (!overlay) {
        overlay = document.createElement('div');
        overlay.id = 'price-history-overlay';
        document.body.appendChild(overlay);
    }

    overlay.innerHTML = `
        <div id="price-history-box">
            <div id="price-history-header">
                <h3>Price history</h3>
                <button class="btn-secondary" onclick="closePriceHistory()">Close</button>
            </div>
            ${history.length === 0 ? '<p>No previous sales to this customer</p>' : `
                <table class="data-table">
                    <thead><tr><th>Date</th><th class="num">Qty</th><th>Unit</th><th class="num">Price</th></tr></thead>
                    <tbody>
                        ${history.map(h => `
                            <tr>
                                <td>${escapeHtml((h.sale.date || '').slice(0, 10))}</td>
                                <td class="num">${h.quantity}</td>
                                <td>${escapeHtml(h.productUnit?.unitName || 'base unit')}</td>
                                <td class="num">${formatMoney(h.unitPrice)}</td>
                            </tr>
                        `).join('')}
                    </tbody>
                </table>
            `}
        </div>
    `;
}

function closePriceHistory() {
    const overlay = document.getElementById('price-history-overlay');
    if (overlay) overlay.remove();
}

function printReceipt() {
    const activeTab = getActiveTab();
    if (activeTab.cart.length === 0) {
        toast('The cart is empty', 'warning');
        return;
    }

    const items = activeTab.cart.map(item => {
        const discountAmount = lineDiscountAmount(item);
        return {
            name: item.name,
            qty: item.qty,
            unit: item.unit,
            discount: discountAmount,
            subtotal: (item.qty * item.unitPrice) - discountAmount
        };
    });

    renderAndPrintReceipt(
        activeTab.selectedCustomer?.name || 'Walk-in',
        new Date().toLocaleString(),
        items,
        computeTotals(activeTab).finalAmount
    );
}

async function loadShopSettings() {
    try {
        const settingsData = await apiGet('/api/settings');
        shopTaxPercentage = settingsData.length > 0 ? settingsData[0].taxPercentage : 0;
    } catch (error) {
        shopTaxPercentage = 0;
        showError(error);
    }
}

function getContextById(contextId) {
    if (!contextId) return getActiveTab();
    if (contextId === 'editingSaleContext') return editingSaleContext;
    return getActiveTab();
}

function saveEditingCartState() {
    // Editing sessions don't need localStorage persistence - intentional no-op
}
