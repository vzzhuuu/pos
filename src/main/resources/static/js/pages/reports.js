async function renderReports() {
    document.getElementById('main-content').innerHTML = `
        <h1>Reports</h1>
        <div id="reports-container">
            <div id="reports-results-area">
                <div id="report-results">
                    <p>Select filters and click Run Report</p>
                </div>
            </div>

            <div id="reports-filters">
                <label>Start Date</label>
                <input type="date" id="report-start"/>

                <label>End Date</label>
                <input type="date" id="report-end"/>

                <label>Customer</label>
                <select id="filter-customer"><option value="">All Customers</option></select>

                <label>Product</label>
                <select id="filter-product"><option value="">All Products</option></select>

                <label>Category</label>
                <select id="filter-category"><option value="">All Categories</option></select>

                <label>Payment Status</label>
                <select id="filter-payment-status">
                    <option value="">All</option>
                    <option value="SETTLED">Settled</option>
                    <option value="PENDING">Pending</option>
                    <option value="PARTIAL">Partial</option>
                </select>

                <label>Group By</label>
                <select id="group-by">
                    <option value="none">No Grouping</option>
                    <option value="product">By Product</option>
                    <option value="customer">By Customer</option>
                </select>

                <button onclick="runReport()" style="margin-top:16px; width:100%;">Run Report</button>
            </div>
        </div>
    `;

    await populateFilterDropdowns();
}

async function populateFilterDropdowns() {
    const customers = await apiGet('/api/customers');
    const products = await apiGet('/api/products');
    const categories = await apiGet('/api/categories');

    const customerSelect = document.getElementById('filter-customer');
    customers.forEach(c => {
        customerSelect.innerHTML += `<option value="${c.id}">${c.name}</option>`;
    });

    const productSelect = document.getElementById('filter-product');
    products.forEach(p => {
        productSelect.innerHTML += `<option value="${p.id}">${p.name}</option>`;
    });

    const categorySelect = document.getElementById('filter-category');
    categories.forEach(cat => {
        categorySelect.innerHTML += `<option value="${cat.id}">${cat.name}</option>`;
    });
}

async function runReport() {
    const startDate = document.getElementById('report-start').value;
    const endDate = document.getElementById('report-end').value;
    const customerId = document.getElementById('filter-customer').value;
    const productId = document.getElementById('filter-product').value;
    const categoryId = document.getElementById('filter-category').value;
    const paymentStatus = document.getElementById('filter-payment-status').value;
    const groupBy = document.getElementById('group-by').value;

    if (!startDate || !endDate) {
        alert('Please select both sart and end dates');
        return;
    }

    const start = startDate + 'T00:00:00';
    const end = endDate + 'T23:59:59';

    let url = `/api/reports/filtered?start=${start}&end=${end}`;
    if (customerId) url += `&customerId=${customerId}`;
    if (productId) url += `&productId=${productId}`;
    if (categoryId) url += `&categoryId=${categoryId}`;
    if (paymentStatus) url += `&paymentStatus=${paymentStatus}`;

    const data = await apiGet(url);

    if (groupBy === 'product') {
        renderGroupedByProduct(data);
    } else if (groupBy === 'customer') {
        renderGroupedByCustomer(data);
    } else {
        renderRawResults(data);
    }
}

function renderRawResults(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No results found</p>`;
        return;
    }
    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr>
                    <th>Date</th>
                    <th>Sale Code</th>
                    <th>Customer</th>
                    <th>Product</th>
                    <th>Qty</th>
                    <th>Unit Price</th>
                    <th>Subtotal</th>
                </tr>
            </thead>
            <tbody>
                ${data.map(item => `
                    <tr>
                        <td>${item.sale.date}</td>
                        <td>${item.sale.saleCode}</td>
                        <td>${item.sale.customer?.name || 'Walk-in'}</td>
                        <td>${item.product.name}</td>
                        <td>${item.quantity}</td>
                        <td>${item.unitPrice.toLocaleString()}</td>
                        <td>${item.subtotal.toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

function renderGroupedByProduct(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No results found</p>`
        return;
    }

    const grouped = {};
    data.forEach(item =>{
        const key = item.product.name;
        if (!grouped[key]) grouped[key] = { qty: 0, revenue: 0 };
        grouped[key].qty += item.quantity;
        grouped[key].revenue += item.subtotal;
    });

    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr><th>Product</th><th>Quantity Sold</th><th>Revenue</th></tr>
            </thead>
            <tbody>
                ${Object.entries(grouped).map(([name, val]) => `
                    <tr>
                        <td>${name}</td>
                        <td>${val.qty}</td>
                        <td>${val.revenue.toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

function renderGroupedByCustomer(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No results found</p>`;
        return;
    }

    const grouped = {};
    data.forEach(item => {
        const key = item.sale.customer?.name || 'Walk-in';
        if (!grouped[key]) grouped[key] = { revenue: 0, transactions: new Set() };
        grouped[key].revenue += item.subtotal;
        grouped[key].transactions.add(item.sale.id);
    });

    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr><th>Customer</th><th>Number of Transactions</th><th>Total Spent</th></tr>
            </thead>
            <tbody>
                ${Object.entries(grouped).map(([name, val]) => `
                    <tr>
                        <td>${name}</td>
                        <td>${val.transactions.size}</td>
                        <td>${val.revenue.toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

