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
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="debts-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadDebts();
}

async function loadDebts() {
    const debts = await apiGet('/api/debts');
    const tbody = document.getElementById('debts-tbody');

    if (debts.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7">No debts Found</td></tr>`;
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
            <td>
                ${debt.paymentStatus !== 'SETTLED' ? `<button onclick="markDebtPaid(${debt.id}, ${debt.amountOwed}, ${debt.sale.id}, ${debt.customer.id})">Mark as Paid</button>` : ''}
            </td>
        </tr>
    `).join('');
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