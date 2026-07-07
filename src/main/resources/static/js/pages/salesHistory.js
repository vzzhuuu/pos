let currentSalesHistoryDate = [];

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
     currentSalesHistoryDate = filtered;
     renderSalesHistoryRows(filtered);
}

let currentSalesHistoryData = [];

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
            <td>${hist.finalAmount}</td>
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
                        <td>${item.unitPrice.toLocaleString()}</td>
                        <td>${item.discount.toLocaleString()}</td>
                        <td>${item.subtotal.toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
        <p>Total: ${sale.finalAmount.toLocaleString()}</p>
    `;
}

let editingNewItems = [];

async function editSaleView(saleId) {
    editingRemovedItemIds = [];
    editingNewItems = [];
    const sale = await apiGet(`/api/sales/${saleId}`);
    const allItems = await apiGet('/api/sale_items');
    const items = allItems.filter(item => item.sale.id === saleId);

    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Editing Sale ${sale.saleCode}</h1>
            <p>Customer: ${sale.customer?.name || 'Walk-in'} (cannot be changed)</p>

            <label>Payment Status</label>
            <select id="edit-payment-status">
                <option value="SETTLED" ${sale.paymentStatus === 'SETTLED' ? 'selected' : ''}>Settled</option>
                <option value="PENDING" ${sale.paymentStatus === 'PENDING' ? 'selected' : ''}>Pending</option>
                <option value="PARTIAL" ${sale.paymentStatus === 'PARTIAL' ? 'selected' : ''}>Partial</option>
            </select>

            <label>Overall Discount</label>
            <input type="number" id="edit-discount" value="${sale.discount}"/>

            <label>Tax</label>
            <input type="number" id="edit-tax" value="${sale.tax}"/>
        </div>

        <div class="search-wrapper">
            <input type="text" id="edit-add-product-search" placeholder="Search product to add..."
                oninput="searchProductToAdd(this.value)"
                onkeydown="handleSearchKeydown(event, 'edit-add-product-search', 'edit-add-product-results')"
                autocomplete="off"/>
            <div id="edit-add-product-results" class="search-results-dropdown"></div>
        </div>

        <table class="data-table" id="edit-items-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Qty</th>
                    <th>Unit Price</th>
                    <th>Discount</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="edit-items-tbody">
                ${items.map(item => `
                    <tr data-item-id="${item.id}">
                        <td>${item.product.name}</td>
                        <td><input type="number" class="edit-qty" value="${item.quantity}" min="0"/></td>
                        <td><input type="number" class="edit-price" value="${item.unitPrice}"/></td>
                        <td><input type="number" class="edit-item-discount" value="${item.discount}"/></td>
                        <td><button onclick="markItemRemoved(${item.id}, this)">Remove</button></td>
                    </tr>
                `).join('')}
            </tbody>
            <tbody id="edit-new-items-tbody"></tbody>
        </table>

        <button onclick="saveEditedSale(${saleId})">Save Changes</button>
        <button onclick="viewSale(${saleId})">Cancel</button>
    `;
}

function markItemRemoved(itemId, buttonEl) {
    editingRemovedItemIds.push(itemId);
    buttonEl.closest('tr').style.display = 'none';
}

async function saveEditedSale(saleId) {
    const sale = await apiGet(`/api/sales/${saleId}`);

    const rows = document.querySelectorAll('#edit-items-tbody tr');
    const updatedItems = [];

     rows.forEach(row => {
        // skip removed items
        if (row.style.display === 'none') return;

        const itemId = parseInt(row.dataset.itemId);
        const qty = parseInt(row.querySelector('.edit-qty').value);
        const price = parseFloat(row.querySelector('.edit-price').value);
        const discount = parseFloat(row.querySelector('.edit-item-discount').value);

        updatedItems.push({
            id: itemId,
            quantity: qty,
            unitPrice: price,
            discount: discount
        });
     });

     const newItems = editingNewItems.map(item => ({
         product: { id: item.productId },
         quantity: item.quantity,
         unitPrice: item.unitPrice,
         discount: item.discount,
         subtotal: (item.quantity * item.unitPrice) - item.discount
     }));

     const payload = {
        saleId: saleId,
        updatedSale: {
            discount: parseFloat(document.getElementById('edit-discount').value),
            tax: parseFloat(document.getElementById('edit-tax').value),
            paymentStatus: document.getElementById('edit-payment-status').value,
            paymentTerm: sale.paymentTerm
        },
        removedItemIds: editingRemovedItemIds,
        updatedItems: updatedItems,
        newItems: newItems
     };

     try {
         await apiPost('/api/sales/edit', payload);
         alert('Sale updated!');
         viewSale(saleId);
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