let shopTaxPercentage = 0;

async function renderSales() {
    const activeTab = getActiveTab();

    document.getElementById('main-content').innerHTML = `
        <div id="sales-tabs">
            ${openSales.map(tab => `
                <button class="${tab.id === activeTabId ? 'tab-active' : ''}" onclick="switchTab('${tab.id}')">
                    ${tab.label} ${tab.selectedCustomer ? '(' + tab.selectedCustomer.name + ')' : ''}
                    <span onclick="event.stopPropagation(); closeTab('${tab.id}')">✕</span>
                </button>
            `).join('')}
            <button onclick="createNewTab()">+ New Sale</button>
        </div>

        <div id="sales-container">
            <div id="sales-left">
                <div class="search-wrapper">
                    <input type="text" id="product-search" placeholder="Search product by name or code..."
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
                            <th>Qty</th>
                            <th>Unit Price</th>
                            <th>Discount</th>
                            <th>Subtotal</th>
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
                               oninput="searchCustomers(this.value)"
                               onkeydown="handleSearchKeydown(event, 'customer-search', 'customer-results')"
                               autocomplete="off"/>
                        <div id="customer-results" class="search-results-dropdown"></div>
                    </div>
                    <div id="selected-customer"></div>
                </div>

                <div id="date-section">
                    <label>Date</label>
                    <input type="text" id="sale-date" readonly/>
                </div>

                <div id="summary-section">
                    <div class="summary-row"><span>Subtotal</span><span id="summary-subtotal">0</span></div>
                    <div class="summary-row"><span>Item + Customer Discount</span><span id="summary-discount">0</span></div>
                        <div class="summary-row">
                            <span>Overall Discount</span>
                            <span>
                                <input type="number" id="overall-discount" value="0" min="0" style="width:60px"
                                       onchange="renderCart()"
                                       onblur="this.value = formatDiscount(this.value); renderCart();"/>
                                <select id="overall-discount-type" onchange="renderCart()">
                                    <option value="dollar">$</option>
                                    <option value="percent">%</option>
                                </select>
                            </span>
                        </div>
                    <div class="summary-row"><span>Tax</span><span id="summary-tax">0</span></div>
                    <div class="summary-row total-row"><span>Total</span><span id="summary-total">0</span></div>
                </div>

                <div id="sales-actions">
                    <button onclick="clearSale()">Clear</button>
                    <button onclick="saveSale()">Save</button>
                    <button onclick="printReceipt()">Print</button>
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
            <small>${activeTab.selectedCustomer.priceTier} · ${activeTab.selectedCustomer.discount}% discount</small>
            <button onclick="clearCustomer()">Change</button>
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

    const customers = await apiGet('/api/customers');
    const filtered = customers.filter(c =>
        (c.name && c.name.toLowerCase().includes(query.toLowerCase())) ||
        (c.phone && c.phone.toLowerCase().includes(query.toLowerCase()))
    );

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No customers found</div>`;
        return;
    }

    resultsDiv.innerHTML = filtered.map(c => `
        <div class="search-result-item" onclick="selectCustomer(${c.id}, '${c.name}', '${c.priceTier}', ${c.discountPercentage})">
            <span class="result-name">${c.name}</span>
            <span class="result-code">${c.priceTier}</span>
        </div>
    `).join('');
}

function selectCustomer(id, name, priceTier, discount) {
    const activeTab = getActiveTab();
        activeTab.selectedCustomer = { id, name, priceTier, discount };
        document.getElementById('customer-results').innerHTML = '';
        document.getElementById('customer-search').value = name;
        document.getElementById('customer-search').disabled = true;
        document.getElementById('selected-customer').innerHTML = `
            <small>${priceTier} · ${discount}% discount</small>
            <button onclick="clearCustomer()">Change</button>
        `;
        saveSalesState();
}

function clearCustomer() {
    const activeTab = getActiveTab();
        if (activeTab.cart.length > 0) {
            if (!confirm('Changing customer will clear the cart. Continue?')) return;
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

    const products = await apiGet('/api/products');
    const filtered = products.filter(p =>
        p.available && (
            p.name.toLowerCase().includes(query.toLowerCase()) ||
            (p.code && p.code.toLowerCase().includes(query.toLowerCase()))
        )
    );

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No products found</div>`;
        return;
    }

    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="addToCart(${p.id}, '${p.code}', '${p.name}', '${p.unit}', ${p.priceRetail}, ${p.priceWholesale}, ${p.stock}, '${contextId || ''}')">
            <span class="result-code">${p.code}</span>
            <span class="result-name">${p.name}</span>
            <span class="result-stock">Stock: ${p.stock}</span>
        </div>
    `).join('');
}

async function addToCart(id, code, name, unit, retailPrice, wholesalePrice, stock, contextId) {
    const context = getContextById(contextId);
    const existing = context.cart.find(item => item.id === id);
    const price = context.selectedCustomer.priceTier === 'WHOLESALE' ? wholesalePrice : retailPrice;
    const units = await apiGet(`/api/product_units/product/${id}`);

    if (existing) {
        existing.qty += 1;
    } else {
        context.cart.push({
            id, code, name,
            unit: unit,
            availableUnits: units,
            selectedUnitId: null,
            qty: 1,
            unitPrice: price,
            baseRetailPrice: retailPrice,
            baseWholesalePrice: wholesalePrice,
            discount: 0,
            discountType: 'dollar',
            stock: stock
        });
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

    if (cart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="10" id="cart-empty">No items in cart</td></tr>`;
        updateSummary(context, 0, 0, 0);
        return;
    }

    tbody.innerHTML = cart.map((item, index) => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        const itemSubtotal = (item.qty * item.unitPrice) - itemDiscountAmount;

        return `
        <tr>
            <td>${index + 1}</td>
            <td>${item.code}</td>
            <td>${item.name}</td>
            <td>
                <select onchange="changeUnit(${index}, this.value, '${context.contextId || ''}')">
                    <option value="" ${!item.selectedUnitId ? 'selected' : ''}>${item.unit} (base)</option>
                    ${item.availableUnits.map(u => `
                        <option value="${u.id}" ${item.selectedUnitId == u.id ? 'selected' : ''}>${u.unitName}</option>
                    `).join('')}
                </select>
            </td>
            <td><input type="number" value="${item.qty}" min="1" onchange="updateCartItem(${index}, 'qty', this.value, '${context.contextId || ''}')" style="width:60px"/></td>
            <td><input type="number" value="${item.unitPrice}" onchange="updateCartItem(${index}, 'unitPrice', this.value, '${context.contextId || ''}')" style="width:80px"/></td>
            <td>
                <input type="number" value="${item.discount}"
                       onchange="updateCartItem(${index}, 'discount', this.value, '${context.contextId || ''}')"
                       onblur="this.value = formatDiscount(this.value)"
                       style="width:50px"/>
                <select onchange="updateCartItem(${index}, 'discountType', this.value, '${context.contextId || ''}')">
                    <option value="dollar" ${item.discountType === 'dollar' ? 'selected' : ''}>$</option>
                    <option value="percent" ${item.discountType === 'percent' ? 'selected' : ''}>%</option>
                </select>
            </td>
            <td>${formatMoney(itemSubtotal)}</td>
            <td><button onclick="showPriceHistory(${item.id}, '${context.contextId || ''}')">History</button></td>
            <td><button onclick="removeFromCart(${index}, '${context.contextId || ''}')">✕</button></td>
        </tr>
        `;
    }).join('');

    const subtotal = cart.reduce((sum, item) => sum + (item.qty * item.unitPrice), 0);
    const totalItemDiscount = cart.reduce((sum, item) => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        return sum + itemDiscountAmount;
    }, 0);

    const customerDiscountForTax = context.selectedCustomer ? (subtotal - totalItemDiscount) * context.selectedCustomer.discount / 100 : 0;
    const amountAfterDiscount = subtotal - totalItemDiscount - customerDiscountForTax;
    const tax = amountAfterDiscount * (shopTaxPercentage / 100);

    updateSummary(context, subtotal, totalItemDiscount, tax);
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
    context.cart[index][field] = field === 'qty'
        ? Math.max(1, parseInt(value, 10) || 1)
        : (field === 'unitPrice' || field === 'discount') ? parseFloat(value) : value;

    if (field === 'qty' && context.cart[index].qty > context.cart[index].stock) {
        if (!confirm(`Warning: stock is ${context.cart[index].stock}. Continue anyway?`)) {
            context.cart[index].qty = context.cart[index].stock;
        }
    }

    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function removeFromCart(index, contextId) {
    const context = getContextById(contextId);
    context.cart.splice(index, 1);
    if (contextId) saveEditingCartState(); else saveSalesState();
    renderCart(context);
}

function updateSummary(context, subtotal, itemDiscount, tax) {
    const customerDiscount = context.selectedCustomer ? (subtotal - itemDiscount) * context.selectedCustomer.discount / 100 : 0;

    const amountAfterFirstTwoLayers = subtotal - itemDiscount - customerDiscount;
    const overallDiscountInput = document.getElementById('overall-discount');
    const overallDiscountType = document.getElementById('overall-discount-type');

    let overallDiscount = 0;
    if (overallDiscountInput && overallDiscountType) {
        const rawValue = parseFloat(overallDiscountInput.value) || 0;
        overallDiscount = overallDiscountType.value === 'percent'
            ? amountAfterFirstTwoLayers * (rawValue / 100)
            : rawValue;
    }

    const totalDiscount = itemDiscount + customerDiscount + overallDiscount;
    const total = subtotal - totalDiscount + tax;

    document.getElementById('summary-subtotal').textContent = formatMoney(subtotal);
    document.getElementById('summary-discount').textContent = formatDiscount(itemDiscount + customerDiscount);
    document.getElementById('summary-tax').textContent = formatMoney(tax);
    document.getElementById('summary-total').textContent = formatMoney(total);
}

function clearSale() {
    const activeTab = getActiveTab();
    activeTab.cart = [];
    activeTab.selectedCustomer = null;
    document.getElementById('customer-search').value = '';
    document.getElementById('customer-search').disabled = false;
    document.getElementById('selected-customer').innerHTML = '';
    saveSalesState();
    renderCart();
}

async function saveSale() {
    const activeTab = getActiveTab();

    if (activeTab.cart.length === 0) {
        alert('Cart is empty!');
        return;
    }

    const isPaid = confirm('Is this sale paid?');
    const paymentStatus = isPaid ? 'SETTLED' : 'PENDING';

    let paymentTerm = 'COD';
    if (!isPaid) {
        const termChoice = prompt('Payment term (COD/WEEKLY/MONTHLY):', 'COD');
        paymentTerm = termChoice ? termChoice.toUpperCase() : 'COD';
    }

    const subtotal = activeTab.cart.reduce((sum, item) => sum + (item.qty * item.unitPrice), 0);
    const discount = activeTab.cart.reduce((sum, item) => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        return sum + itemDiscountAmount;
    }, 0);
    const customerDiscount = activeTab.selectedCustomer ? (subtotal - discount) * activeTab.selectedCustomer.discount / 100 : 0;

    const amountAfterFirstTwoLayers = subtotal - discount - customerDiscount;
    const overallDiscountInput = document.getElementById('overall-discount');
    const overallDiscountType = document.getElementById('overall-discount-type');

    let overallDiscount = 0;
    if (overallDiscountInput && overallDiscountType) {
        const rawValue = parseFloat(overallDiscountInput.value) || 0;
        overallDiscount = overallDiscountType.value === 'percent'
        ? amountAfterFirstTwoLayers * (rawValue / 100)
        : rawValue;
    }

    const amountAfterAllDiscount = amountAfterFirstTwoLayers - overallDiscount;
    const tax = amountAfterAllDiscount * (shopTaxPercentage / 100);
    const finalAmount = amountAfterAllDiscount + tax;

    const payload = {
        sale: {
            user: { id: currentUser.id },
            customer: activeTab.selectedCustomer ? { id: activeTab.selectedCustomer.id } : null,
            total: subtotal,
            discount: discount + customerDiscount + overallDiscount,
            tax: tax,
            finalAmount: finalAmount,
            paymentStatus: paymentStatus,
            paymentTerm: paymentTerm,
            date: new Date().toISOString()
        },
        overallDiscount: overallDiscount,
        items: activeTab.cart.map(item => {
            const itemDiscountAmount = item.discountType === 'percent'
                ? (item.qty * item.unitPrice) * (item.discount / 100)
                : item.discount;
            return {
                product: { id: item.id },
                productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
                quantity: item.qty,
                unitPrice: item.unitPrice,
                discount: itemDiscountAmount,
                subtotal: (item.qty * item.unitPrice) - itemDiscountAmount
            };
        })
    };

    try {
        await apiPost('/api/sales/complete', payload);
        alert('Sale saved!');
        clearSale();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function showPriceHistory(productId) {
    const activeTab = getActiveTab();
    const history = await apiGet(`/api/reports/price-history?productId=${productId}&customerId=${activeTab.selectedCustomer.id}`);

    let overlay = document.getElementById(`price-history-overlay`);
    if (!overlay) {
        overlay = document.createElement('div');
        overlay.id = 'price-history-overlay';
        document.body.appendChild(overlay);
    }

    overlay.innerHTML = `
        <div id="price-history-box">
            <div id="price-history-header">
                <h3>Price History</h3>
                <button class="btn-secondary" onclick="closePriceHistory()">Close</button>
            </div>
            ${history.length === 0 ? '<p>No previous sales to this customer</p>' : `
                <table class="data-table">
                    <thead><tr><th>Date</th><th>Qty</th><th>Unit</th><th>Price</th></tr></thead>
                    <tbody>
                        ${history.map(h => `
                            <tr>
                                <td>${h.sale.date}</td>
                                <td>${h.quantity}</td>
                                <td>${h.productUnit?.unitName || 'base unit'}</td>
                                <td>${formatMoney(h.unitPrice)}</td>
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
        alert('Cart is empty!');
        return;
    }

    const items = activeTab.cart.map(item => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        return {
            name: item.name,
            qty: item.qty,
            unit: item.unit,
            discount: itemDiscountAmount,
            subtotal: (item.qty * item.unitPrice) - itemDiscountAmount
        };
    });
    const total = items.reduce((sum, i) => sum + i.subtotal, 0);

    renderAndPrintReceipt(
        activeTab.selectedCustomer?.name || 'Walk-in',
        new Date().toLocaleString(),
        items,
        total
    );
}

async function loadShopSettings() {
    const settingsData = await apiGet('/api/settings');
    shopTaxPercentage = settingsData.length > 0 ? settingsData[0].taxPercentage : 0;
}

function getContextById(contextId) {
    if (!contextId) return getActiveTab();
    if (contextId === 'editingSaleContext') return editingSaleContext;
    return getActiveTab();
}

function saveEditingCartState() {
    // Editing sessions don't need localStorage persistence - intentional no-op
}