let currentDebtsData = [];

function renderDebts() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Debts</h1>
            <input type="month" id="debts-month"/>
            <button onclick="loadDebts()">Filter</button>
            <button class="btn-secondary" onclick="clearDebtsFilter()">Show All</button>
            <input type="text" id="debts-search" placeholder="Search by customer..." oninput="filterDebtsTable()"/>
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
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="debts-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
    `;

    const now = new Date();
    document.getElementById('debts-month').value =
        `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

    loadDebts();
}

async function loadDebts() {
    const monthValue = document.getElementById('debts-month').value;
        const debts = await apiGet('/api/debts');

        let filtered = debts;
        if (monthValue) {
            filtered = debts.filter(debt => debt.dueDate && debt.dueDate.startsWith(monthValue));
        }

        currentDebtsData = filtered;
        renderDebtsRows(filtered);
}

function renderDebtsRows(data) {
    const tbody = document.getElementById('debts-tbody');
    if (data.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No debts found</td></tr>`;
        return;
    }
    tbody.innerHTML = data.map(debt => `
        <tr>
            <td>${debt.id}</td>
            <td>${debt.customer?.name}</td>
            <td>${formatMoney(debt.amountOwed)}</td>
            <td>${formatMoney(debt.amountPaid)}</td>
            <td>${debt.dueDate}</td>
            <td>${debt.paymentStatus}</td>
            <td>
                ${debt.paymentStatus !== 'SETTLED' ? `<button onclick="recordDebtPayment(${debt.id}, ${(debt.amountOwed - debt.amountPaid).toFixed(2)})">Record Payment</button>` : ''}
            </td>
        </tr>
    `).join('');
}

function filterDebtsTable() {
    const query = document.getElementById('debts-search').value.toLowerCase();
    const filtered = currentDebtsData.filter(debt =>
        debt.customer?.name && debt.customer.name.toLowerCase().includes(query)
    );
    renderDebtsRows(filtered);
}

function clearDebtsFilter() {
    document.getElementById('debts-month').value = '';
    document.getElementById('debts-search').value = '';
    renderDebtsRows(currentDebtsData);
}

async function recordDebtPayment(id, remaining) {
    const input = prompt(`Payment amount (remaining ${formatMoney(remaining)}):`, remaining);
    if (input === null) return;               // cancelled
    const amount = parseFloat(input);
    if (!(amount > 0)) {
        alert('Enter an amount greater than 0');
        return;
    }
    await apiPost(`/api/debts/${id}/payments`, { amount: amount });
    loadDebts();
}