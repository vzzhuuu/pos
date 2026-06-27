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