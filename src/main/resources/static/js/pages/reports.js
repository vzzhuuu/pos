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
                <div class="search-wrapper">
                    <input type="text" id="filter-customer-search" placeholder="All Customers"
                           oninput="searchReportCustomers(this.value)"
                           onkeydown="handleSearchKeydown(event, 'filter-customer-search', 'filter-customer-results')"
                           autocomplete="off"/>
                    <div id="filter-customer-results" class="search-results-dropdown"></div>
                </div>
                <input type="hidden" id="filter-customer-id" value=""/>

                <label>Product</label>
                <div class="search-wrapper">
                    <input type="text" id="filter-product-search" placeholder="All Products"
                           oninput="searchReportProducts(this.value)"
                           onkeydown="handleSearchKeydown(event, 'filter-product-search', 'filter-product-results')"
                           autocomplete="off"/>
                    <div id="filter-product-results" class="search-results-dropdown"></div>
                </div>
                <input type="hidden" id="filter-product-id" value=""/>

                <label>Category</label>
                <div class="search-wrapper">
                    <input type="text" id="filter-category-search" placeholder="All Categories"
                           oninput="searchReportCategories(this.value)"
                           onkeydown="handleSearchKeydown(event, 'filter-category-search', 'filter-category-results')"
                           autocomplete="off"/>
                    <div id="filter-category-results" class="search-results-dropdown"></div>
                </div>
                <input type="hidden" id="filter-category-id" value=""/>

                <label>Supplier</label>
                <div class="search-wrapper">
                    <input type="text" id="filter-supplier-search" placeholder="All Suppliers"
                           oninput="searchReportSuppliers(this.value)"
                           onkeydown="handleSearchKeydown(event, 'filter-supplier-search', 'filter-supplier-results')"
                           autocomplete="off"/>
                    <div id="filter-supplier-results" class="search-results-dropdown"></div>
                </div>
                <input type="hidden" id="filter-supplier-id" value=""/>

                <label>Tax Status</label>
                <select id="filter-tax-status">
                    <option value="">All</option>
                    <option value="true">Taxed</option>
                    <option value="false">Not Taxed</option>
                </select>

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
}

async function searchReportCustomers(query) {
    const resultsDiv = document.getElementById('filter-customer-results');
    if (query.length < 1) {
        resultsDiv.innerHTML = '';
        document.getElementById('filter-customer-id').value = '';
        return;
    }

    const customers = await apiGet('/api/customers');
    const filtered = customers.filter(c => c.name && c.name.toLowerCase().includes(query.toLowerCase()));

    resultsDiv.innerHTML = filtered.map(c => `
        <div class="search-result-item" onclick="selectReportCustomer(${c.id}, '${c.name}')">
            <span>${c.name}</span>
        </div>
    `).join('');
}

function selectReportCustomer(id, name) {
    document.getElementById('filter-customer-search').value = name;
    document.getElementById('filter-customer-id').value = id;
    document.getElementById('filter-customer-results').innerHTML = '';
}

async function searchReportProducts(query) {
    const resultsDiv = document.getElementById('filter-product-results');
    if (query.length < 1) {
        resultsDiv.innerHTML = '';
        document.getElementById('filter-product-id').value = '';
        return;
    }

    const products = await apiGet('/api/products');
    const filtered = products.filter(p => p.name && p.name.toLowerCase().includes(query.toLowerCase()));

    resultsDiv.innerHTML = filtered.map(p => `
        <div class="search-result-item" onclick="selectReportProduct(${p.id}, '${p.name}')">
            <span>${p.name}</span>
        </div>
    `).join('');
}

function selectReportProduct(id, name) {
    document.getElementById('filter-product-search').value = name;
    document.getElementById('filter-product-id').value = id;
    document.getElementById('filter-product-results').innerHTML = '';
}

async function searchReportCategories(query) {
    const resultsDiv = document.getElementById('filter-category-results');
    if (query.length < 1) {
        resultsDiv.innerHTML = '';
        document.getElementById('filter-category-id').value = '';
        return;
    }

    const categories = await apiGet('/api/categories');
    const filtered = categories.filter(c => c.name && c.name.toLowerCase().includes(query.toLowerCase()));

    resultsDiv.innerHTML = filtered.map(c => `
        <div class="search-result-item" onclick="selectReportCategory(${c.id}, '${c.name}')">
            <span>${c.name}</span>
        </div>
    `).join('');
}

function selectReportCategory(id, name) {
    document.getElementById('filter-category-search').value = name;
    document.getElementById('filter-category-id').value = id;
    document.getElementById('filter-category-results').innerHTML = '';
}

async function searchReportSuppliers(query) {
    const resultsDiv = document.getElementById('filter-supplier-results');
    if (query.length < 1) {
        resultsDiv.innerHTML = '';
        document.getElementById('filter-supplier-id').value = '';
        return;
    }

    const suppliers = await apiGet('/api/suppliers');
    const filtered = suppliers.filter(s => s.name && s.name.toLowerCase().includes(query.toLowerCase()));

    resultsDiv.innerHTML = filtered.map(s => `
        <div class="search-result-item" onclick="selectReportSupplier(${s.id}, '${s.name}')">
            <span>${s.name}</span>
        </div>
    `).join('');
}

function selectReportSupplier(id, name) {
    document.getElementById('filter-supplier-search').value = name;
    document.getElementById('filter-supplier-id').value = id;
    document.getElementById('filter-supplier-results').innerHTML = '';
}

async function runReport() {
    const startDate = document.getElementById('report-start').value;
    const endDate = document.getElementById('report-end').value;
    const customerId = document.getElementById('filter-customer-id').value;
    const productId = document.getElementById('filter-product-id').value;
    const categoryId = document.getElementById('filter-category-id').value;
    const supplierId = document.getElementById('filter-supplier-id').value;
    const isTaxed = document.getElementById('filter-tax-status').value;
    const paymentStatus = document.getElementById('filter-payment-status').value;
    const groupBy = document.getElementById('group-by').value;

    if (!startDate || !endDate) {
        toast('Select both start and end dates', 'warning');
        return;
    }

    const start = startDate + 'T00:00:00';
    const end = endDate + 'T23:59:59';

    let url = `/api/reports/filtered?start=${start}&end=${end}`;
    if (customerId) url += `&customerId=${customerId}`;
    if (productId) url += `&productId=${productId}`;
    if (categoryId) url += `&categoryId=${categoryId}`;
    if (supplierId) url += `&supplierId=${supplierId}`;
    if (isTaxed) url += `&isTaxed=${isTaxed}`;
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
                        <td>${formatMoney(item.unitPrice)}</td>
                        <td>${formatMoney(item.subtotal)}</td>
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
                        <td>${formatMoney(val.revenue)}</td>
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
                        <td>${formatMoney(val.revenue)}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

