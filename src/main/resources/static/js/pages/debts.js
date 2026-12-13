let currentDebtsData = [];
let debtsPage = 0;
let debtsTotalPages = 0;
let debtsTotal = 0;
let debtsTimer = null;
let debtsRequest = 0;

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
            <button onclick="navigate('receivePayment')">Receive payment</button>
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
        <div id="debts-pager" class="page-actions"></div>
    `;

    const now = new Date();
    document.getElementById('debts-month').value =
        `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

    loadDebts();
}

async function loadDebts(page = 0) {
    const thisRequest = ++debtsRequest;
    try {
        const month = document.getElementById('debts-month').value;
        const text = document.getElementById('debts-search').value.trim();
        const params = new URLSearchParams({ page: page, size: 50 });
        if (month) params.set('month', month);
        if (text) params.set('q', text);
        const result = await apiGet('/api/debts/search?' + params.toString());
        if (thisRequest !== debtsRequest) return;
        debtsPage = result.page;
        debtsTotalPages = result.totalPages;
        debtsTotal = result.totalElements;
        currentDebtsData = result.content;
        renderDebtsRows(result.content);
        renderDebtsPager();
    } catch (error) {
        showError(error);
    }
}

function filterDebtsTable() {
    clearTimeout(debtsTimer);
    debtsTimer = setTimeout(() => loadDebts(0), 300);
}

function renderDebtsPager() {
    const pager = document.getElementById('debts-pager');
    if (!pager) return;
    if (debtsTotalPages <= 1) {
        pager.innerHTML = `<span class="muted">${debtsTotal} debt${debtsTotal === 1 ? '' : 's'}</span>`;
        return;
    }
    pager.innerHTML = `
        <button class="btn-secondary" ${debtsPage === 0 ? 'disabled' : ''}
                onclick="loadDebts(${debtsPage - 1})">Previous</button>
        <span class="muted">Page ${debtsPage + 1} of ${debtsTotalPages} · ${debtsTotal} debts</span>
        <button class="btn-secondary" ${debtsPage >= debtsTotalPages - 1 ? 'disabled' : ''}
                onclick="loadDebts(${debtsPage + 1})">Next</button>`;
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
                <button class="btn-small btn-secondary" onclick="showDebtReceipts(${debt.id})">Receipts</button>
                ${debt.paymentStatus !== 'SETTLED'
            ? `<button class="btn-small" onclick="recordDebtPayment(${debt.id}, ${remaining.toFixed(2)})">Record payment</button>`
            : ''}
            </td>
        </tr>`;
    }).join('');
}

function clearDebtsFilter() {
    document.getElementById('debts-month').value = '';
    document.getElementById('debts-search').value = '';
    loadDebts();
}

async function recordDebtPayment(id, remaining) {
    let methods;
    let accounts;
    try {
        [methods, accounts] = await Promise.all([
            apiGet('/api/payment-methods'),
            apiGet('/api/payment-accounts')
        ]);
    } catch (error) {
        showError(error);
        return;
    }

    const methodByCode = Object.fromEntries(methods.map(m => [m.code, m]));
    const chosen = v => methodByCode[v.methodCode];
    const primary = accounts.find(a => a.primary) || accounts[0];
    const accountOptions = accounts.length > 0
        ? accounts.map(a => ({ value: a.id, label: a.name + (a.bankName ? ` (${a.bankName})` : '') }))
        : [{ value: '', label: 'No shop account yet - ask the owner to add one' }];

    const values = await formDialog({
        title: 'Record payment',
        submitText: 'Record payment',
        intro: `Remaining on this debt: ${formatMoney(remaining)}`,
        fields: [
            { name: 'amount', label: 'Payment amount', type: 'number', step: '0.01', min: 0.01, required: true, value: remaining },
            { name: 'methodCode', label: 'Payment method', type: 'select', required: true, value: 'CASH',
                options: methods.map(m => ({ value: m.code, label: m.name })) },
            { name: 'accountId', label: 'Received into', type: 'select', required: true, value: primary?.id,
                options: accountOptions, visible: v => chosen(v)?.needsAccount },
            { name: 'reference', label: 'Reference', required: true, visible: v => chosen(v)?.needsReference },
            { name: 'chequeNumber', label: 'Cheque / giro number', required: true, visible: v => chosen(v)?.needsChequeInfo },
            { name: 'chequeDueDate', label: 'Due date', type: 'date', required: true, visible: v => chosen(v)?.needsChequeInfo },
            { name: 'note', label: 'Note (optional)' }
        ]
    });
    if (!values) return;

    try {
        const result = await apiPost(`/api/debts/${id}/payments`, {
            amount: values.amount,
            methodCode: values.methodCode,
            accountId: values.accountId ? Number(values.accountId) : null,
            reference: values.reference || null,
            chequeNumber: values.chequeNumber || null,
            chequeDueDate: values.chequeDueDate || null,
            note: values.note || null
        });
        toast(`Payment recorded. Receipt ${result.receiptNumber}`, 'success', 6000);
        loadDebts();
    } catch (error) {
        showError(error);
    }
}

// Which receipts paid this debt, oldest first. A posted receipt can be voided from here.
async function showDebtReceipts(debtId) {
    let receipts;
    try {
        receipts = await apiGet(`/api/receipts/by-debt/${debtId}`);
    } catch (error) {
        showError(error);
        return;
    }

    const canVoid = can('DEBT_PAYMENT');
    const rows = receipts.map(r => `
        <tr>
            <td style="white-space: nowrap;">${escapeHtml(r.receiptNumber)}${r.status === 'REVERSED' ? ' <span class="chip chip-warning">voided</span>' : ''}</td>
            <td style="white-space: nowrap;">${String(r.paidAt).slice(0, 10)}</td>
            <td class="num">
                ${formatMoney(r.amount)}
                ${r.amount !== r.receiptTotal ? `<div class="muted" style="font-size: 12px;">of ${formatMoney(r.receiptTotal)}</div>` : ''}
            </td>
            <td>${r.methods.map(escapeHtml).join('<br/>')}</td>
            <td>${escapeHtml(r.createdBy ?? '')}</td>
            <td style="white-space: nowrap;">
                <button class="btn-small btn-secondary" onclick="printReceipt(${r.paymentId})">Print</button>
                <button class="btn-small btn-secondary" onclick="printPartPaymentAcknowledgement(${r.paymentId})">Debt ack.</button>
                ${canVoid && r.status === 'POSTED'
            ? `<button class="btn-small btn-secondary" data-void="${r.paymentId}" data-number="${escapeHtml(r.receiptNumber)}">Void</button>`
            : ''}
            </td>
        </tr>
        ${r.note ? `<tr><td colspan="6" class="muted">Note: ${escapeHtml(r.note)}</td></tr>` : ''}
    `).join('');

    const modal = openModal({
        title: 'Receipts for this debt',
        bodyHtml: `
            <table class="data-table">
                <thead>
                    <tr><th>Receipt</th><th>Date</th><th class="num">Paid to this debt (of receipt)</th><th>Method</th><th>Recorded by</th><th></th></tr>
                </thead>
                <tbody>${rows || '<tr><td colspan="6">No payments yet.</td></tr>'}</tbody>
            </table>
            <div class="modal-actions"><button type="button" class="btn-secondary" data-act="close">Close</button></div>`
    });
    modal.box.classList.add('modal-wide');
    modal.box.querySelector('[data-act="close"]').onclick = modal.close;

    modal.box.querySelectorAll('[data-void]').forEach(button => {
        button.onclick = async () => {
            modal.close();   // one dialog at a time
            await voidReceipt(Number(button.dataset.void), button.dataset.number);
            showDebtReceipts(debtId);
        };
    });
}

async function voidReceipt(paymentId, receiptNumber) {
    const values = await formDialog({
        title: `Void receipt ${receiptNumber}`,
        submitText: 'Void receipt',
        danger: true,
        intro: 'The receipt stays in the history, marked voided. Every invoice it paid will owe that money again.',
        fields: [
            { name: 'reason', label: 'Reason', required: true, placeholder: 'e.g. Typed the wrong amount' }
        ]
    });
    if (!values) return;

    try {
        const result = await apiPost(`/api/receipts/${paymentId}/void`, { reason: values.reason });
        toast(`Receipt ${result.receiptNumber} voided`, 'success', 6000);
        loadDebts(debtsPage);
    } catch (error) {
        if (error.code !== 'CANCELLED') showError(error);
    }
}