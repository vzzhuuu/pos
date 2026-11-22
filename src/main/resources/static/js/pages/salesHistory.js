let currentSalesHistoryData = [];
let editingSaleContext = null;
let editingRemovedItemIds = [];

function renderSalesHistory() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Sales History</h1>
            <input type="month" id="sales-history-month"/>
            <button onclick="loadSalesHistory()">Filter</button>
            <button class="btn-secondary" onclick="clearSalesHistoryFilter()">Show All</button>
            <input type="text" id="sales-history-search" placeholder="Search by sale code or customer..." oninput="filterSalesHistoryTable()"/>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Customer Name</th>
                    <th>Total</th>
                    <th>Payment Status</th>
                    <th>Date</th>
                    <th>Is Modified</th>
                    <th>View Sale</th>
                </tr>
            </thead>
            <tbody id="salesHistory-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
    `;

    const now = new Date();
    document.getElementById('sales-history-month').value =
        `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

    loadSalesHistory();
}

async function loadSalesHistory() {
    const monthValue = document.getElementById('sales-history-month').value;
    const history = await apiGet('/api/sales');

    let filtered = history;
    if (monthValue) {
        filtered = history.filter(hist => hist.date && hist.date.startsWith(monthValue));
    }

    currentSalesHistoryData = filtered;
    renderSalesHistoryRows(filtered);
}

async function loadSalesHistory() {
    const monthValue = document.getElementById('sales-history-month').value;
    const history = await apiGet('/api/sales');

    let filtered = history;
    if (monthValue) {
        filtered = history.filter(hist => hist.date && hist.date.startsWith(monthValue));
    }

    currentSalesHistoryData = filtered;
    renderSalesHistoryRows(filtered);
}

function renderSalesHistoryRows(data) {
    const tbody = document.getElementById('salesHistory-tbody');
    if (data.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No sales found</td></tr>`;
        return;
    }
    tbody.innerHTML = data.map(hist => `
        <tr>
            <td>${hist.id}</td>
            <td>${hist.customer?.name}</td>
            <td>${formatMoney(hist.finalAmount)}</td>
            <td>${hist.paymentStatus}</td>
            <td>${hist.date}</td>
            <td>${hist.modified}</td>
            <td><button onclick="viewSale(${hist.id})">View</button></td>
        </tr>
    `).join('');
}

function filterSalesHistoryTable() {
    const query = document.getElementById('sales-history-search').value.toLowerCase();
    const filtered = currentSalesHistoryData.filter(hist =>
        (hist.saleCode && hist.saleCode.toLowerCase().includes(query)) ||
        (hist.customer?.name && hist.customer.name.toLowerCase().includes(query))
    );
    renderSalesHistoryRows(filtered);
}

function clearSalesHistoryFilter() {
    document.getElementById('sales-history-search').value = '';
    renderSalesHistoryRows(currentSalesHistoryData);
}

async function viewSale(saleId) {
    const sale = await apiGet(`/api/sales/${saleId}`);
    const allItems = await apiGet('/api/sale_items');
    const items = allItems.filter(item => item.sale.id === saleId);

    document.getElementById('main-content').innerHTML = `
        <div>
            <button onclick="renderSalesHistory()">← Back to Sales History</button>
            <button onclick="editSaleView(${saleId})">Edit Sale</button>
            <button onclick="printSaleReceipt(${saleId})">Print</button>
            <h1>Sale ${sale.saleCode}</h1>
            <p>Customer: ${sale.customer?.name || 'Walk-in'}</p>
            <p>Date: ${sale.date}</p>
            <p>Payment Status: ${sale.paymentStatus}</p>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Unit</th>
                    <th>Qty</th>
                    <th>Unit Price</th>
                    <th>Discount</th>
                    <th>Subtotal</th>
                </tr>
            </thead>
            <tbody>
                ${items.map(item => `
                    <tr>
                        <td>${item.product.name}</td>
                        <td>${item.productUnit?.unitName || item.product.unit}</td>
                        <td>${item.quantity}</td>
                        <td>${formatMoney(item.unitPrice)}</td>
                        <td>${formatDiscount(item.discount)}</td>
                        <td>${formatMoney(item.subtotal)}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
        <p>Total: ${formatMoney(sale.finalAmount)}</p>
    `;
}

let editingNewItems = [];

async function editSaleView(saleId) {
    editingRemovedItemIds = [];
    const sale = await apiGet(`/api/sales/${saleId}`);
    const allItems = await apiGet('/api/sale_items');
    const items = allItems.filter(item => item.sale.id === saleId);

    const cartItems = [];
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

    renderEditSalePage(sale);
}

function renderEditSalePage(sale) {
    document.getElementById('main-content').innerHTML = `
        <h1>Editing Sale ${sale.saleCode}</h1>
        <div id="sales-container">
            <div id="sales-left">
                <div class="search-wrapper">
                    <input type="text" id="product-search" placeholder="Search product by name or code..."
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
                    <input type="text" id="customer-search" value="${sale.customer?.name || 'Walk-in'}" disabled/>
                </div>

                <div id="date-section">
                    <label>Date</label>
                    <input type="text" id="sale-date" value="${sale.date}" readonly/>
                </div>

                <div id="summary-section">
                    <div class="summary-row"><span>Subtotal</span><span id="summary-subtotal">0</span></div>
                    <div class="summary-row"><span>Discount</span><span id="summary-discount">0</span></div>
                    <div class="summary-row"><span>Tax</span><span id="summary-tax">0</span></div>
                    <div class="summary-row total-row"><span>Total</span><span id="summary-total">0</span></div>
                </div>

                <div id="sales-actions">
                    <button onclick="saveEditedSale()">Save</button>
                    <button onclick="printSaleReceipt(${sale.id})">Print</button>
                </div>
            </div>
        </div>
    `;

    renderCart(editingSaleContext);
}

function markItemRemoved(itemId, buttonEl) {
    editingRemovedItemIds.push(itemId);
    buttonEl.closest('tr').style.display = 'none';
}

async function saveEditedSale() {
    const saleId = editingSaleContext.saleId;
    const sale = await apiGet(`/api/sales/${saleId}`);

    const reason = prompt('Why is this sale being corrected? (required)');
    if (!reason || !reason.trim()) {
        alert('A reason is required');
        return;
    }

    // lines that were removed in the editor are simply left out
    const keptCart = editingSaleContext.cart.filter(item =>
        !(item.saleItemId && editingRemovedItemIds.includes(item.saleItemId)));

    const items = keptCart.map(item => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        return {
            product: { id: item.id },
            productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
            quantity: item.qty,
            unitPrice: item.unitPrice,
            discount: itemDiscountAmount
        };
    });

    const subtotal = editingSaleContext.cart.reduce((sum, item) => sum + (item.qty * item.unitPrice), 0);
    const totalItemDiscount = editingSaleContext.cart.reduce((sum, item) => {
        const itemDiscountAmount = item.discountType === 'percent'
            ? (item.qty * item.unitPrice) * (item.discount / 100)
            : item.discount;
        return sum + itemDiscountAmount;
    }, 0);
    const customerDiscount = editingSaleContext.selectedCustomer
        ? (subtotal - totalItemDiscount) * editingSaleContext.selectedCustomer.discount / 100
        : 0;
    const amountAfterDiscount = subtotal - totalItemDiscount - customerDiscount;
    const tax = amountAfterDiscount * (shopTaxPercentage / 100);

    const payload = {
        saleId: saleId,
        reason: reason.trim(),
        updatedSale: {
            discount: totalItemDiscount + customerDiscount,
            tax: tax,
            paymentStatus: sale.paymentStatus,
            paymentTerm: sale.paymentTerm
        },
        items: items
    };

    try {
        const result = await apiPost('/api/sales/edit', payload);
        const balance = Number(result.balance);
        const note = balance > 0 ? `Customer owes ${formatMoney(balance)} more.`
            : balance < 0 ? `Refund ${formatMoney(-balance)} to the customer.`
                : 'No money difference.';
        alert(`Sale corrected. New sale ${result.newSaleCode}. ${note}`);
        viewSale(result.newSaleId);
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function searchProductToAdd(query) {
    const resultsDiv = document.getElementById('edit-add-product-results');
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

    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="addNewItemToEdit(${p.id}, '${p.name}', ${p.priceRetail})">
            <span class="result-name">${p.name}</span>
        </div>
    `).join('');
}

function addNewItemToEdit(productId, productName, price) {
    editingNewItems.push({ productId, productName, quantity: 1, unitPrice: price, discount: 0 });
    renderNewItemsRows();
    document.getElementById('edit-add-product-results').innerHTML = '';
    document.getElementById('edit-add-product-search').value = '';
}

function renderNewItemsRows() {
    document.getElementById('edit-new-items-tbody').innerHTML = editingNewItems.map((item, index) => `
        <tr>
            <td>${item.productName} (new)</td>
            <td><input type="number" value="${item.quantity}" min="1" onchange="updateNewItem(${index}, 'quantity', this.value)"/></td>
            <td><input type="number" value="${item.unitPrice}" onchange="updateNewItem(${index}, 'unitPrice', this.value)"/></td>
            <td><input type="number" value="${item.discount}" onchange="updateNewItem(${index}, 'discount', this.value)"/></td>
            <td><button onclick="removeNewItem(${index})">Remove</button></td>
        </tr>
    `).join('');
}

function updateNewItem(index, field, value) {
    editingNewItems[index][field] = parseFloat(value);
    renderNewItemsRows();
}

function removeNewItem(index) {
    editingNewItems.splice(index, 1);
    renderNewItemsRows();
}

async function printSaleReceipt(saleId) {
    const sale = await apiGet(`/api/sales/${saleId}`);
    const allItems = await apiGet('/api/sale_items');
    const items = allItems.filter(item => item.sale.id === saleId).map(item => ({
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
}