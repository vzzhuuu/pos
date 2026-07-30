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
                ${debt.paymentStatus !== 'SETTLED' ? `<button onclick="markDebtPaid(${debt.id}, ${debt.amountOwed}, ${debt.sale.id}, ${debt.customer.id})">Mark as Paid</button>` : ''}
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

async function markDebtPaid(id, amountOwed, saleId, customerId) {
    if (confirm('Mark this debt as fully paid?')) {
        await apiPut(`/api/debts/${id}`, {
            sale: { id: saleId },
            customer: { id: customerId },
            amountOwed: amountOwed,
            amountPaid: amountOwed,
            dueDate: null,
            paymentStatus: 'SETTLED'
        });

        // Update the linked sale's payment status
        const sale = await apiGet(`/api/sales/${saleId}`);
        await apiPut(`/api/sales/${saleId}`, {
            user: sale.user,
            customer: sale.customer,
            total: sale.total,
            tax: sale.tax,
            discount: sale.discount,
            finalAmount: sale.finalAmount,
            paymentStatus: 'SETTLED',
            paymentTerm: sale.paymentTerm,
            date: sale.date
        });

        loadDebts();
    }
}