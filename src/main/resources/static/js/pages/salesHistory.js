function renderSalesHistory() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Sales History</h1>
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

    loadSalesHistory();
}

async function loadSalesHistory() {
    const history = await apiGet('/api/sales');
    const tbody = document.getElementById('salesHistory-tbody');

    if (history.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No sales Found</td></tr>`;
        return;
    }

    tbody.innerHTML = history.map(hist => `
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

async function viewSale(saleId) {
    const sale = await apiGet(`/api/sales/${saleId}`);
    const allItems = await apiGet('/api/sale_items');
    const items = allItems.filter(item => item.sale.id === saleId);

    document.getElementById('main-content').innerHTML = `
        <div>
            <button onclick="renderSalesHistory()">← Back to Sales History</button>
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