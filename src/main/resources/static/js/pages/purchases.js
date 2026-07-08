let purchaseCart = []
let selectedSupplier = null;

function renderPurchases() {
    document.getElementById('main-content').innerHTML = `
        <div id="purchases-container">
            <div id="purchases-left">
                <div class="search-wrapper">
                    <input type="text" id="purchase-product-search" placeholder="Search product by name or code..."
                           oninput="searchPurchaseProducts(this.value)"
                           onkeydown="handleSearchKeydown(event, 'purchase-product-search', 'purchase-search-results')"
                           autocomplete="off"/>
                    <div id="purchase-search-results" class="search-results-dropdown"></div>
                </div>

                <table id="purchase-cart-table" class="data-table">
                    <thead>
                        <tr>
                            <th>Code</th>
                            <th>Product</th>
                            <th>Qty</th>
                            <th>Buy Price</th>
                            <th>Expiry Date</th>
                            <th>Subtotal</th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody id="purchase-cart-tbody">
                        <tr><td colspan="7">No items</td></tr>
                    </tbody>
                </table>
            </div>

            <div id="purchases-right">
                <label>Supplier</label>
                <div class="search-wrapper">
                    <input type="text" id="supplier-search" placeholder="Search supplier..."
                           oninput="searchSuppliers(this.value)"
                           onkeydown="handleSearchKeydown(event, 'supplier-search', 'supplier-results')"
                           autocomplete="off"/>
                    <div id="supplier-results" class="search-results-dropdown"></div>
                </div>
                <div id="selected-supplier"></div>

                <label>Date</label>
                <input type="text" id="purchase-date" readonly/>

                <div id="purchase-summary">
                    <span>Total: </span><span id="purchase-total">0</span>
                </div>

                <button onclick="clearPurchase()">Clear</button>
                <button onclick="savePurchase()">Save</button>
            </div>
        </div>
    `;

    document.getElementById('purchase-date').value = new Date().toLocaleDateString();
}

async function searchSuppliers(query) {
    const resultsDiv = document.getElementById('supplier-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = ''
        return;
    }

    const suppliers = await apiGet('/api/suppliers');
    const filtered = suppliers.filter(s =>
        (s.name && s.name.toLowerCase().includes(query.toLowerCase()))
    );

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class = "search-no-results">No suppliers found</div>`
        return;
    }

    resultsDiv.innerHTML = filtered.map(s => `
        <div class="search-result-item" onclick="selectSupplier(${s.id}, '${s.name}')">
            <span class="result-name">${s.name}</span>
        </div>
    `).join('');
}

function selectSupplier(id, name) {
    selectedSupplier = { id, name };
    document.getElementById('supplier-results').innerHTML = '';
    document.getElementById('supplier-search').value = name;
    document.getElementById('selected-supplier').innerHTML = `
        <small>Selected</small>
        <button onclick="clearSupplier()">Change</button>
    `;
}

function clearSupplier() {
    if (purchaseCart.length > 0) {
        if (!confirm('Changing supplier will clear the cart. Continue?')) return;
        purchaseCart = [];
        renderPurchaseCart();
    }
    selectedSupplier = null;
    document.getElementById('supplier-search').value = '';
    document.getElementById('selected-supplier').innerHTML = '';
}

async function searchPurchaseProducts(query) {
    if (!selectedSupplier) {
        document.getElementById('purchase-search-results').innerHTML =
            `<div class="search-no-results">Please select a supplier first</div>`;
        return;
    }

    const resultsDiv = document.getElementById('purchase-search-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }

    const products = await apiGet('/api/products');
    const filtered = products.filter(p =>
        p.name.toLowerCase().includes(query.toLowerCase()) ||
        p.code.toLowerCase().includes(query.toLowerCase())
    );

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No products found</div>`;
        return;
    }

    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="addToPurchaseCart(${p.id}, '${p.code}', '${p.name}')">
            <span class="result-code">${p.code}</span>
            <span class="result-name">${p.name}</span>
        </div>
    `).join('');
}

function addToPurchaseCart(id, code, name) {
    const existing = purchaseCart.find(item => item.id === id);

    if (existing) {
        existing.qty += 1;
    } else {
        purchaseCart.push({
            id, code, name,
            qty: 1,
            buyPrice: 0,
            expiryDate: ''
        });
    }

    document.getElementById('purchase-search-results').innerHTML = '';
    document.getElementById('purchase-product-search').value = '';
    renderPurchaseCart();
}

function renderPurchaseCart() {
    const tbody = document.getElementById('purchase-cart-tbody');

    if (purchaseCart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No items</td></tr>`;
        document.getElementById('purchase-total').textContent = '0';
        return;
    }

    tbody.innerHTML = purchaseCart.map((item, index) => `
        <tr>
            <td>${item.code}</td>
            <td>${item.name}</td>
            <td><input type="number" value="${item.qty}" min="1" onchange="updatePurchaseItem(${index}, 'qty', this.value)" style="width:60px"/></td>
            <td><input type="number" value="${item.buyPrice}" onchange="updatePurchaseItem(${index}, 'buyPrice', this.value)" style="width:80px"/></td>
            <td><input type="date" onblur="updatePurchaseItem(${index}, 'expiryDate', this.value)"/></td>
            <td>${(item.qty * item.buyPrice).toLocaleString()}</td>
            <td><button onclick="removeFromPurchaseCart(${index})">✕</button></td>
        </tr>
    `).join('');

    const total = purchaseCart.reduce((sum, item) => sum + (item.qty * item.buyPrice), 0);
    document.getElementById('purchase-total').textContent = total.toLocaleString();
}

function updatePurchaseItem(index, field, value) {
    purchaseCart[index][field] = field === 'qty' || field === 'buyPrice' ? parseFloat(value) : value;
    renderPurchaseCart();
}

function removeFromPurchaseCart(index) {
    purchaseCart.splice(index, 1);
    renderPurchaseCart();
}

function clearPurchase() {
    purchaseCart = []
    selectedSupplier = null;
    document.getElementById('supplier-search').value = '';
    document.getElementById('selected-supplier').innerHTML = '';
    renderPurchaseCart();
}

async function savePurchase() {
    if (purchaseCart.length === 0) {
        alert('No items in purchase!');
        return;
    }
    if (!selectedSupplier) {
        alert('Please select a supplier!');
        return;
    }

    const total = purchaseCart.reduce((sum, item) => sum + (item.qty * item.buyPrice), 0);

    const payload = {
        purchase: {
            supplier: { id: selectedSupplier.id },
            user: { id: currentUser.id },
            totalAmount: total,
            date: new Date().toISOString()
        },
        items: purchaseCart.map(item => ({
            product: { id: item.id },
            quantity: item.qty,
            buyPrice: item.buyPrice,
            subtotal: item.qty * item.buyPrice,
            expiryDate: item.expiryDate ? item.expiryDate + 'T00:00:00' : null
        }))
    };

    try {
        await apiPost('/api/purchases/complete', payload);
        alert('Purchase saved!');
        clearPurchase();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}