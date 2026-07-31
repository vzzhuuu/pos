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
                            <th>Unit</th>
                            <th>Qty</th>
                            <th>Base Price</th>
                            <th>Discount</th>
                            <th>Buy Price</th>
                            <th>Tax</th>
                            <th>Expiry Date</th>
                            <th>Subtotal</th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody id="purchase-cart-tbody">
                        <tr><td colspan="11">No items</td></tr>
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
    document.getElementById('supplier-search').disabled = true;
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
    document.getElementById('supplier-search').disabled = false;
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

async function addToPurchaseCart(id, code, name) {
    const existing = purchaseCart.find(item => item.id === id);

    if (existing) {
        existing.qty += 1;
    } else {
        const units = await apiGet(`/api/product_units/product/${id}`);
        purchaseCart.push({
            id, code, name,
            unit: 'base',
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

    if (purchaseCart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="11">No items</td></tr>`;
        document.getElementById('purchase-total').textContent = '0';
        return;
    }

    tbody.innerHTML = purchaseCart.map((item, index) => {
        const discountAmount = item.discountType === 'percent'
            ? item.basePrice * (item.supplier / 100)
            : item.supplierDiscount;
        const buyPrice = item.basePrice - discountAmount;
        const itemSubtotal = (item.qty * buyPrice) + item.tax;

    return `
        <tr>
            <td>${item.code}</td>
            <td>${item.name}</td>
            <td>
                <select onchange="updatePurchaseItem(${index}, 'selectedUnitId', this.value)">
                    <option value="" ${!item.selectedUnitId ? 'selected' : ''}>base</option>
                    ${item.availableUnits.map(u => `
                        <option value="${u.id}" ${item.selectedUnitId === u.id ? 'selected' : ''}>${u.unitName}</option>
                    `).join('')}
                </select>
            </td>
            <td><input type="number" value="${item.qty}" min="1" onchange="updatePurchaseItem(${index}, 'qty', this.value)" style="width:50px"/></td>
            <td><input type="number" value="${item.basePrice}" onchange="updatePurchaseItem(${index}, 'basePrice', this.value)" style="width:70px"/></td>
            <td>
                <input type="number" value="${item.supplierDiscount}" onchange="updatePurchaseItem(${index}, 'supplierDiscount', this.value)" style="width:50px"/>
                <select onchange="updatePurchaseItem(${index}, 'discountType', this.value)">
                    <option value="dollar" ${item.discountType === 'dollar' ? 'selected' : ''}>$</option>
                    <option value="percent" ${item.discountType === 'percent' ? 'selected' : ''}>%</option>
                </select>
            </td>
            <td>${formatMoney(buyPrice)}</td>
            <td>$<input type="number" value="${item.tax}" onchange="updatePurchaseItem(${index}, 'tax', this.value)" style="width:50px"/></td>
            <td><input type="date" onblur="updatePurchaseItem(${index}, 'expiryDate', this.value)"/></td>
            <td>${formatMoney(itemSubtotal)}</td>
            <td><button onclick="removeFromPurchaseCart(${index})">✕</button></td>
        </tr>
        `;
    }).join('');

    const total = purchaseCart.reduce((sum, item) => {
        const discountAmount = item.discountType === 'percent'
            ? item.basePrice * (item.supplierDiscount / 100)
            : item.supplierDiscount;
        const buyPrice = item.basePrice - discountAmount;
        return sum + (item.qty * buyPrice) + item.tax;
    }, 0);
    document.getElementById('purchase-total').textContent = formatMoney(total);
}

function updatePurchaseItem(index, field, value) {
    const numericFields =['qty', 'basePrice', 'supplierDiscount', 'tax'];
    if (field === 'selectedUnitId') {
        purchaseCart[index][field] = value ? parseInt(value) : null;
    } else if (numericFields.includes(field)) {
        purchaseCart[index][field] = parseFloat(value) || 0;
    } else {
        purchaseCart[index][field] = numericFields.includes(field) ? parseFloat(value) : value;
    }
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
    document.getElementById('supplier-search').disabled = false;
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

    const total = purchaseCart.reduce((sum, item) => {
        const discountAmount = item.discountType === 'percent'
            ? item.basePrice * (item.supplierDiscount / 100)
            : item.supplierDiscount;
        const buyPrice = item.basePrice - discountAmount;
        return sum + (item.qty * buyPrice) + item.tax;
    }, 0);

    const payload = {
        purchase: {
            supplier: { id: selectedSupplier.id },
            user: { id: currentUser.id },
            totalAmount: total,
            date: new Date().toISOString()
        },
        items: purchaseCart.map(item => {
            const discountAmount = item.discountType === 'percent'
                ? item.basePrice * (item.supplierDiscount / 100)
                : item.supplierDiscount;
            const buyPrice = item.basePrice - discountAmount;
            const itemSubtotal = (item.qty * buyPrice) + item.tax;

            return {
                product: { id: item.id },
                productUnit: item.selectedUnitId ? { id: item.selectedUnitId } : null,
                quantity: item.qty,
                basePrice: item.basePrice,
                supplierDiscount: item.supplierDiscount,
                discountType: item.discountType,
                buyPrice: buyPrice,
                tax: item.tax,
                subtotal: itemSubtotal,
                expiryDate: item.expiryDate ? item.expiryDate + 'T00:00:00' : null
            };
        })
    };

    try {
        await apiPost('/api/purchases/complete', payload);
        alert('Purchase saved!');
        clearPurchase();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}