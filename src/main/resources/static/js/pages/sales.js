let cart = [];
let selectedCustomer = null;

function renderSales() {
    document.getElementById('main-content').innerHTML = `
        <div id="sales-container">

            <!-- Left: Product Search + Cart -->
            <div id="sales-left">
                <input type="text" id="product-search" placeholder="Search product by name or code..."
                       oninput="searchProducts(this.value)" autocomplete="off"/>
                <div id="search-results"></div>

                <table id="cart-table">
                    <thead>
                        <tr>
                            <th>Code</th>
                            <th>Product</th>
                            <th>Unit</th>
                            <th>Qty</th>
                            <th>Unit Price</th>
                            <th>Discount</th>
                            <th>Subtotal</th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody id="cart-tbody">
                        <tr><td colspan="8" id="cart-empty">No items in cart</td></tr>
                    </tbody>
                </table>
            </div>

            <!-- Right: Customer + Summary -->
            <div id="sales-right">
                <div id="customer-section">
                    <label>Customer</label>
                    <input type="text" id="customer-search" placeholder="Search customer..."
                           oninput="searchCustomers(this.value)" autocomplete="off"/>
                    <div id="customer-results"></div>
                    <div id="selected-customer"></div>
                </div>

                <div id="date-section">
                    <label>Date</label>
                    <input type="text" id="sale-date" readonly/>
                </div>

                <div id="summary-section">
                    <div class="summary-row">
                        <span>Subtotal</span>
                        <span id="summary-subtotal">0</span>
                    </div>
                    <div class="summary-row">
                        <span>Discount</span>
                        <span id="summary-discount">0</span>
                    </div>
                    <div class="summary-row">
                        <span>Tax</span>
                        <span id="summary-tax">0</span>
                    </div>
                    <div class="summary-row total-row">
                        <span>Total</span>
                        <span id="summary-total">0</span>
                    </div>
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
}

async function searchCustomers(query) {
    const resultsDiv = document.getElementById('customer-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }

    const customers = await apiGet('/api/customers');
    const filtered = customers.filter(c =>
        c.name.toLowerCase().includes(query.toLowerCase()) ||
        c.phone.toLowerCase().includes(query.toLowerCase())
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
    selectedCustomer = { id, name, priceTier, discount };
    document.getElementById('customer-results').innerHTML = '';
    document.getElementById('customer-search').value = name;
    document.getElementById('selected-customer').innerHTML = `
        <small>${priceTier} · ${discount}% discount</small>
    `;
}

async function searchProducts(query) {
    const resultsDiv = document.getElementById('search-results');

    if (query.length < 2) {
        resultsDiv.innerHTML = '';
        return;
    }

    const products = await apiGet('/api/products');
    const filtered = products.filter(p =>
        p.available && (
            p.name.toLowerCase().includes(query.toLowerCase()) ||
            p.code.toLowerCase().includes(query.toLowerCase())
        )
    );

    if (filtered.length === 0) {
        resultsDiv.innerHTML = `<div class="search-no-results">No products found</div>`;
        return;
    }

    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="addToCart(${p.id}, '${p.code}', '${p.name}', '${p.unit}', ${p.sellPrice}, ${p.stock})">
            <span class="result-code">${p.code}</span>
            <span class="result-name">${p.name}</span>
            <span class="result-stock">Stock: ${p.stock}</span>
        </div>
    `).join('');
}

function addToCart(id, code, name, unit, price, stock) {
    const existing = cart.find(item => item.id === id);

    if (existing) {
        existing.qty += 1;
    } else {
        cart.push({
            id, code, name, unit,
            qty: 1,
            unitPrice: price,
            discount: 0,
            stock: stock
        });
    }

    document.getElementById('search-results').innerHTML = '';
    document.getElementById('product-search').value = '';
    renderCart();
}

function renderCart() {
    const tbody = document.getElementById('cart-tbody');

    if (cart.length === 0) {
        tbody.innerHTML = `<tr><td colspan="8" id="cart-empty">No items in cart</td></tr>`;
        updateSummary(0, 0, 0);
        return;
    }

    tbody.innerHTML = cart.map((item, index) => `
        <tr>
            <td>${item.code}</td>
            <td>${item.name}</td>
            <td><input type="text" value="${item.unit}" onchange="updateCartItem(${index}, 'unit', this.value)" style="width:60px"/></td>
            <td><input type="number" value="${item.qty}" min="1" onchange="updateCartItem(${index}, 'qty', this.value)" style="width:60px"/></td>
            <td><input type="number" value="${item.unitPrice}" onchange="updateCartItem(${index}, 'unitPrice', this.value)" style="width:80px"/></td>
            <td><input type="number" value="${item.discount}" onchange="updateCartItem(${index}, 'discount', this.value)" style="width:60px"/></td>
            <td>${((item.qty * item.unitPrice) - item.discount).toLocaleString()}</td>
            <td><button onclick="removeFromCart(${index})">✕</button></td>
        </tr>
    `).join('');

    const subtotal = cart.reduce((sum, item) => sum + (item.qty * item.unitPrice), 0);
    const discount = cart.reduce((sum, item) => sum + item.discount, 0);
    updateSummary(subtotal, discount, 0);
}

function updateCartItem(index, field, value) {
    cart[index][field] = field === 'qty' || field === 'unitPrice' || field === 'discount'
        ? parseFloat(value) : value;

    // Stock warning
    if (field === 'qty' && cart[index].qty > cart[index].stock) {
        if (!confirm(`Warning: stock is ${cart[index].stock}. Continue anyway?`)) {
            cart[index].qty = cart[index].stock;
        }
    }

    renderCart();
}

function removeFromCart(index) {
    cart.splice(index, 1);
    renderCart();
}

function updateSummary(subtotal, discount, tax) {
    document.getElementById('summary-subtotal').textContent = subtotal.toLocaleString();
    document.getElementById('summary-discount').textContent = discount.toLocaleString();
    document.getElementById('summary-tax').textContent = tax.toLocaleString();
    document.getElementById('summary-total').textContent = (subtotal - discount + tax).toLocaleString();
}

function clearSale() {
    cart = [];
    selectedCustomer = null;
    document.getElementById('customer-search').value = '';
    document.getElementById('selected-customer').innerHTML = '';
    renderCart();
}

async function saveSale() {
    if (cart.length === 0) {
        alert('Cart is empty!')
        return;
    }

    const isPaid = confirm('Is this sale paid?');
    const paymentStatus = isPaid ? 'SETTLED' : 'PENDING';

    const subtotal = cart.reduce((sum, item) => sum + (item.qty * item.unitPrice), 0);
    const discount = cart.reduce((sum, item) => sum + item.discount, 0);
    const tax = 0;
    const finalAmount = subtotal - discount + tax;

     const payload = {
        sale: {
            user: { id: 1 },
            customer: selectedCustomer ? { id: selectedCustomer.id } : null,
            total: subtotal,
            discount: discount,
            tax: tax,
            finalAmount: finalAmount,
            paymentStatus: paymentStatus,
            date: new Date().toISOString()
        },
        items: cart.map(item => ({
            product: { id: item.id },
            quantity: item.qty,
            unitPrice: item.unitPrice,
            discount: item.discount,
            subtotal: (item.qty * item.unitPrice) - item.discount
        }))
     };

    const result = await apiPost('/api/sales/complete', payload);

    if (!isPaid && selectedCustomer) {
        await apiPost('/api/debts', {
            sale: { id: result.id },
            customer: { id: selectedCustomer.id },
            amountOwed: finalAmount,
            amountPaid: 0,
            paymentStatus: 'PENDING'
        });
    }

    alert('Sale saved!');
    clearSale();
}

