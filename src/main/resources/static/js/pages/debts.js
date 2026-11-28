let currentDebtsData = [];

function renderDebts() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Debts</h1>
            <span class="spacer"></span>
            <input type="text" id="debts-search" placeholder="Search by customer..."
                   oninput="filterDebtsTable()" style="max-width: 240px; margin: 0;"/>
            <input type="month" id="debts-month" style="max-width: 170px; margin: 0;"/>
            <button onclick="loadDebts()">Filter</button>
            <button class="btn-secondary" onclick="clearDebtsFilter()">Show all</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Customer</th>
                    <th class="num">Amount owed</th>
                    <th class="num">Amount paid</th>
                    <th class="num">Remaining</th>
                    <th>Due date</th>
                    <th>Status</th>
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
    try {
        const monthValue = document.getElementById('debts-month').value;
        const debts = await apiGet('/api/debts');

        let filtered = debts;
        if (monthValue) {
            filtered = debts.filter(debt => debt.dueDate && debt.dueDate.startsWith(monthValue));
        }

        currentDebtsData = filtered;
        renderDebtsRows(filtered);
    } catch (error) {
        showError(error);
    }
}

function debtStatusChip(status) {
    const label = String(status || '').replace(/_/g, ' ').toLowerCase();
    const cls = status === 'SETTLED' ? 'chip-success' : 'chip-warning';
    return `<span class="chip ${cls}">${escapeHtml(label)}</span>`;
}

function renderDebtsRows(data) {
    const tbody = document.getElementById('debts-tbody');
    if (data.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No debts found</td></tr>`;
        return;
    }
    tbody.innerHTML = data.map(debt => {
        const remaining = debt.amountOwed - debt.amountPaid;
        return `
        <tr>
            <td>${escapeHtml(debt.customer?.name ?? '')}</td>
            <td class="num">${formatMoney(debt.amountOwed)}</td>
            <td class="num">${formatMoney(debt.amountPaid)}</td>
            <td class="num">${formatMoney(remaining)}</td>
            <td>${escapeHtml(debt.dueDate ?? '')}</td>
            <td>${debtStatusChip(debt.paymentStatus)}</td>
            <td>
                ${debt.paymentStatus !== 'SETTLED'
            ? `<button class="btn-small" onclick="recordDebtPayment(${debt.id}, ${remaining.toFixed(2)})">Record payment</button>`
            : ''}
            </td>
        </tr>`;
    }).join('');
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
    loadDebts();
}

async function recordDebtPayment(id, remaining) {
    const values = await formDialog({
        title: 'Record payment',
        submitText: 'Record payment',
        intro: `Remaining on this debt: ${formatMoney(remaining)}`,
        fields: [
            { name: 'amount', label: 'Payment amount', type: 'number', step: '0.01', min: 0.01, required: true, value: remaining }
        ]
    });
    if (!values) return;

    try {
        await apiPost(`/api/debts/${id}/payments`, { amount: values.amount });
        toast('Payment recorded');
        loadDebts();
    } catch (error) {
        showError(error);
    }
}
