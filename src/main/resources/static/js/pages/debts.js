function renderDebts() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Debts</h1>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Customer Name</th>
                    <th>Amount Owed</th>
                    <th>Amount Paid</th>
                    <th>Due Date</th>
                    <th>Payment Status</th>
                </tr>
            </thead>
            <tbody id="debts-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadDebts();
}

async function loadDebts() {
    const debts = await apiGet('/api/debts');
    const tbody = document.getElementById('debts-tbody');

    if (debts.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6">No debts Found</td></tr>`;
        return;
    }

    tbody.innerHTML = debts.map(debt => `
        <tr>
            <td>${debt.id}</td>
            <td>${debt.customer?.name}</td>
            <td>${debt.amountOwed}</td>
            <td>${debt.amountPaid}</td>
            <td>${debt.dueDate}</td>
            <td>${debt.paymentStatus}</td>
        </tr>
    `).join('');
}