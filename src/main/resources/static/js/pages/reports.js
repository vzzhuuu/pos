function renderReports() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Reports</h1>
        </div>
        <div id="report-controls">
            <label>Start Date</label>
            <input type="date" id="report-start"/>

            <label>End Date</label>
            <input type="date" id="report-end"/>

            <label>Report Type</label>
            <select id="report-type">
                <option value="by-product">Sales by Product</option>
                <option value="by-customer">Sales by Customer</option>
                <option value="profit-by-product">Profit by Product</option>
            </select>

            <button onclick="runReport()">Run Report</button>
        </div>

        <div id="report-results">
            <p>Select filters and click Run Report</p>
        </div>
    `;
}

async function runReport() {
    const startDate = document.getElementById('report-start').value;
    const endDate = document.getElementById('report-end').value;
    const reportType = document.getElementById('report-type').value;

    if (!startDate || !endDate) {
        alert('Please select both sart and end dates');
        return;
    }

    const start = startDate + 'T00:00:00';
    const end = endDate + 'T23:59:59';

    let data;
    if (reportType === 'by-product') {
            data = await apiGet(`/api/reports/by-product?start=${start}&end=${end}`);
            renderByProductReport(data);
        } else if (reportType === 'by-customer') {
            data = await apiGet(`/api/reports/by-customer?start=${start}&end=${end}`);
            renderByCustomerReport(data);
        } else if (reportType === 'profit-by-product') {
            data = await apiGet(`/api/reports/profit-by-product?start=${start}&end=${end}`);
            renderProfitReport(data);
        }
}

function renderByProductReport(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No data for this period</p>`;
        return;
    }
    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr><th>Product</th><th>Quantity Sold</th><th>Revenue</th></tr>
            </thead>
            <tbody>
                ${data.map(row => `
                    <tr>
                        <td>${row[0]}</td>
                        <td>${row[1]}</td>
                        <td>${row[2].toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

function renderByCustomerReport(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No data for this period</p>`;
        return;
    }
    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr><th>Customer</th><th>Number of Sales</th><th>Total Revenue</th></tr>
            </thead>
            <tbody>
                ${data.map(row => `
                    <tr>
                        <td>${row[0]}</td>
                        <td>${row[1]}</td>
                        <td>${row[2].toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

function renderProfitReport(data) {
    const resultsDiv = document.getElementById('report-results');
    if (data.length === 0) {
        resultsDiv.innerHTML = `<p>No data for this period</p>`;
        return;
    }
    resultsDiv.innerHTML = `
        <table class="data-table">
            <thead>
                <tr><th>Product</th><th>Qty Sold</th><th>Revenue</th><th>Cost</th><th>Profit</th></tr>
            </thead>
            <tbody>
                ${data.map(row => `
                    <tr>
                        <td>${row.productName}</td>
                        <td>${row.quantitySold}</td>
                        <td>${row.revenue.toLocaleString()}</td>
                        <td>${row.cost.toLocaleString()}</td>
                        <td>${row.profit.toLocaleString()}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}