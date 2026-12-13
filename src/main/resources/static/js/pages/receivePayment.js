// Receive Payment: one customer pays, possibly several invoices at once, possibly with several methods.
// State lives in `rp` while the page is open. Nothing is saved until Confirm.
let rp = null;

async function renderReceivePayment() {
    const main = document.getElementById('main-content');
    main.innerHTML = '<p>Loading...</p>';

    let customers, methods, accounts;
    try {
        [customers, methods, accounts] = await Promise.all([
            apiGet('/api/receipts/customers'),
            apiGet('/api/payment-methods'),
            apiGet('/api/payment-accounts')
        ]);
    } catch (error) {
        showError(error);
        return;
    }

    rp = {
        customers, methods, accounts,
        customerId: '',
        invoices: [],
        lines: [],
        note: '',
        requestKey: newRequestKey(),
        saving: false
    };
    rp.lines.push(rpNewLine());

    main.innerHTML = `
        <div class="page-actions">
            <h1>Receive Payment</h1>
        </div>

        <div class="page-actions">
            <label for="rp-customer">Customer</label>
            <select id="rp-customer" onchange="rpPickCustomer(this.value)" style="max-width: 360px; margin: 0;">
                <option value="">Select a customer with open invoices...</option>
                ${customers.map(c => `
                    <option value="${c.customerId}">${escapeHtml(c.name)} - owes ${formatMoney(c.remaining)}</option>
                `).join('')}
            </select>
            <button class="btn-secondary" onclick="rpPrintAcknowledgement()">Print debt acknowledgement</button>
        </div>

        <h3>Invoices</h3>
        <div class="page-actions">
            <button class="btn-secondary" onclick="rpSelectAll(true)">Select all</button>
            <button class="btn-secondary" onclick="rpSelectAll(false)">Clear</button>
            <button class="btn-secondary" onclick="rpPayAll()">Pay all in full</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th></th>
                    <th>Invoice</th>
                    <th>Date</th>
                    <th>Due</th>
                    <th class="num">Total</th>
                    <th class="num">Paid</th>
                    <th class="num">Remaining</th>
                    <th class="num">Pay now (optional)</th>
                    <th class="num">Will pay</th>
                </tr>
            </thead>
            <tbody id="rp-invoices"></tbody>
        </table>

        <h3>How they pay</h3>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Method</th>
                    <th>Received into</th>
                    <th>Details</th>
                    <th class="num">Amount</th>
                    <th></th>
                </tr>
            </thead>
            <tbody id="rp-lines"></tbody>
        </table>
        <div class="page-actions">
            <button class="btn-secondary" onclick="rpAddLine()">+ Add another method</button>
            <input type="text" id="rp-note" placeholder="Note (optional)" style="max-width: 320px; margin: 0;"
                   oninput="rp.note = this.value"/>
        </div>

        <div id="rp-totals" class="page-actions"></div>
        <div class="page-actions">
            <button id="rp-confirm" onclick="rpConfirm()">Confirm payment</button>
            <span id="rp-problem"></span>
        </div>
    `;

    rpRenderInvoices();
    rpRenderLines();
    rpRefresh();

    // Coming from the Debts page with a customer already chosen
    if (window.receivePaymentCustomerId) {
        const id = String(window.receivePaymentCustomerId);
        window.receivePaymentCustomerId = null;
        if (customers.some(c => String(c.customerId) === id)) {
            document.getElementById('rp-customer').value = id;
            rpPickCustomer(id);
        }
    }
}

function rpNewLine() {
    const primary = rp.accounts.find(a => a.primary) || rp.accounts[0];
    return {
        methodCode: 'CASH',
        accountId: primary ? primary.id : '',
        amount: '',
        touched: false,
        reference: '',
        chequeNumber: '',
        chequeDueDate: ''
    };
}

function rpMethod(code) {
    return rp.methods.find(m => m.code === code) || {};
}

async function rpPickCustomer(customerId) {
    rp.customerId = customerId;
    rp.invoices = [];
    rp.lines = [rpNewLine()];
    rp.requestKey = newRequestKey();
    if (customerId) {
        try {
            const invoices = await apiGet('/api/receipts/invoices?customerId=' + customerId);
            // Oldest first: this is also the order the server fills them in
            invoices.sort((a, b) => String(a.saleDate).localeCompare(String(b.saleDate)) || a.debtId - b.debtId);
            rp.invoices = invoices.map(i => ({ ...i, selected: false, typed: '', pay: 0, problem: '' }));
        } catch (error) {
            showError(error);
        }
    }
    rpRenderInvoices();
    rpRenderLines();
    rpRefresh();
}

// ---------- invoices ----------

function rpRenderInvoices() {
    const body = document.getElementById('rp-invoices');
    if (rp.invoices.length === 0) {
        body.innerHTML = `<tr><td colspan="9">${rp.customerId ? 'No open invoices.' : 'Pick a customer first.'}</td></tr>`;
        return;
    }
    body.innerHTML = rp.invoices.map((inv, index) => `
        <tr>
            <td><input type="checkbox" ${inv.selected ? 'checked' : ''} onchange="rpToggleInvoice(${index}, this.checked)"/></td>
            <td>${escapeHtml(inv.saleCode)}</td>
            <td>${String(inv.saleDate).slice(0, 10)}</td>
            <td>${inv.dueDate ? String(inv.dueDate).slice(0, 10) : '-'}</td>
            <td class="num">${formatMoney(inv.total)}</td>
            <td class="num">${formatMoney(inv.paid)}</td>
            <td class="num">${formatMoney(inv.remaining)}</td>
            <td class="num">
                <input type="number" step="0.01" min="0.01" value="${inv.typed}" ${inv.selected ? '' : 'disabled'}
                       oninput="rpTypeInvoice(${index}, this.value)" style="max-width: 120px; margin: 0;"/>
            </td>
            <td class="num" id="rp-pay-${index}">-</td>
        </tr>
    `).join('');
}

function rpToggleInvoice(index, checked) {
    rp.invoices[index].selected = checked;
    if (!checked) rp.invoices[index].typed = '';
    rpSuggestAmount();
    rpRenderInvoices();
    rpRenderLines();
    rpRefresh();
}

function rpTypeInvoice(index, value) {
    rp.invoices[index].typed = value;
    rpSuggestAmount();
    rpRefresh();
    rpFillLineAmount();
}

function rpSelectAll(selected) {
    rp.invoices.forEach(i => { i.selected = selected; if (!selected) i.typed = ''; });
    rpSuggestAmount();
    rpRenderInvoices();
    rpRenderLines();
    rpRefresh();
}

// "Pay all in full": tick everything, leave the typed boxes empty, so each invoice is paid off oldest first.
function rpPayAll() {
    rp.invoices.forEach(i => { i.selected = true; i.typed = ''; });
    rp.lines.forEach(l => { l.touched = false; });
    rpSuggestAmount();
    rpRenderInvoices();
    rpRenderLines();
    rpRefresh();
}

// While the person has not typed an amount themselves and there is one method line,
// fill that line with what the ticked invoices need.
function rpSuggestAmount() {
    if (rp.lines.length !== 1 || rp.lines[0].touched) return;
    const needed = rp.invoices.filter(i => i.selected).reduce((sum, i) => {
        const typed = Number(i.typed);
        return sum + (i.typed !== '' && typed > 0 ? typed : i.remaining);
    }, 0);
    rp.lines[0].amount = needed > 0 ? String(round2(needed)) : '';
}

function rpFillLineAmount() {
    const first = document.getElementById('rp-line-amount-0');
    if (first && rp.lines.length === 1) first.value = rp.lines[0].amount;
}

// ---------- method lines ----------

function rpRenderLines() {
    const accountOptions = rp.accounts.length > 0
        ? rp.accounts.map(a => ({ id: a.id, label: a.name + (a.bankName ? ` (${a.bankName})` : '') }))
        : [];

    document.getElementById('rp-lines').innerHTML = rp.lines.map((line, index) => {
        const method = rpMethod(line.methodCode);
        const account = method.needsAccount
            ? (accountOptions.length > 0
                ? `<select onchange="rpEditLine(${index}, 'accountId', this.value)" style="margin: 0;">
                       ${accountOptions.map(a => `<option value="${a.id}" ${String(a.id) === String(line.accountId) ? 'selected' : ''}>${escapeHtml(a.label)}</option>`).join('')}
                   </select>`
                : '<em>No shop account yet</em>')
            : '-';

        let details = '';
        if (method.needsReference) {
            details += `<input type="text" placeholder="Reference" value="${escapeHtml(line.reference)}"
                        oninput="rpEditLine(${index}, 'reference', this.value)" style="margin: 0;"/>`;
        }
        if (method.needsChequeInfo) {
            details += `<input type="text" placeholder="Cheque / giro number" value="${escapeHtml(line.chequeNumber)}"
                        oninput="rpEditLine(${index}, 'chequeNumber', this.value)" style="margin: 0;"/>
                        <input type="date" value="${line.chequeDueDate}"
                        oninput="rpEditLine(${index}, 'chequeDueDate', this.value)" style="margin: 0;"/>`;
        }

        return `
        <tr>
            <td>
                <select onchange="rpChangeMethod(${index}, this.value)" style="margin: 0;">
                    ${rp.methods.map(m => `<option value="${m.code}" ${m.code === line.methodCode ? 'selected' : ''}>${escapeHtml(m.name)}</option>`).join('')}
                </select>
            </td>
            <td>${account}</td>
            <td>${details || '-'}</td>
            <td class="num">
                <input type="number" step="0.01" min="0.01" id="rp-line-amount-${index}" value="${line.amount}"
                       oninput="rpEditLine(${index}, 'amount', this.value)" style="max-width: 140px; margin: 0;"/>
            </td>
            <td>${rp.lines.length > 1 ? `<button class="btn-small btn-secondary" onclick="rpRemoveLine(${index})">Remove</button>` : ''}</td>
        </tr>`;
    }).join('');
}

function rpChangeMethod(index, code) {
    rp.lines[index].methodCode = code;
    rpRenderLines();
    rpRefresh();
}

function rpEditLine(index, field, value) {
    rp.lines[index][field] = value;
    if (field === 'amount') rp.lines[index].touched = true;
    rpRefresh();
}

function rpAddLine() {
    rp.lines.push(rpNewLine());
    rpRenderLines();
    rpRefresh();
}

function rpRemoveLine(index) {
    rp.lines.splice(index, 1);
    rpRenderLines();
    rpRefresh();
}

// ---------- the sums ----------

// Works out how much each ticked invoice will take. This mirrors what the server does:
// typed amounts first, then the rest of the money fills the other ticked invoices oldest first.
function rpWork() {
    const received = round2(rp.lines.reduce((sum, l) => sum + (Number(l.amount) || 0), 0));
    let pool = received;
    const picked = rp.invoices.filter(i => i.selected);

    picked.forEach(i => { i.pay = 0; i.problem = ''; });

    picked.forEach(i => {
        if (i.typed === '') return;
        const typed = Number(i.typed);
        if (!(typed > 0)) {
            i.problem = 'Must be more than 0';
        } else if (typed > i.remaining) {
            i.problem = 'More than remaining';
        } else {
            i.pay = typed;
            pool = round2(pool - typed);
        }
    });

    picked.forEach(i => {
        if (i.typed !== '' || pool <= 0) return;
        i.pay = Math.min(pool, i.remaining);
        pool = round2(pool - i.pay);
    });

    return { received, picked, leftover: pool };
}

function rpRefresh() {
    const work = rpWork();
    const applied = round2(work.picked.reduce((sum, i) => sum + i.pay, 0));

    rp.invoices.forEach((inv, index) => {
        const cell = document.getElementById('rp-pay-' + index);
        if (!cell) return;
        if (!inv.selected) cell.textContent = '-';
        else if (inv.problem) cell.textContent = inv.problem;
        else cell.textContent = inv.pay > 0 ? formatMoney(inv.pay) : 'Not reached';
    });

    document.getElementById('rp-totals').innerHTML = `
        <strong>Received: ${formatMoney(work.received)}</strong>
        <span>Applied to invoices: ${formatMoney(applied)}</span>
        <span>Left over: ${formatMoney(work.leftover)}</span>
    `;

    const problem = rpProblem(work);
    document.getElementById('rp-problem').textContent = problem;
    document.getElementById('rp-confirm').disabled = rp.saving || problem !== '';
}

// The first thing stopping Confirm, or '' when it is fine to go.
function rpProblem(work) {
    if (!rp.customerId) return 'Pick a customer.';
    if (work.picked.length === 0) return 'Tick the invoices being paid.';
    if (work.picked.some(i => i.problem)) return 'Fix the amounts marked in the invoice list.';
    if (work.received <= 0) return 'Enter the amount received.';

    for (const line of rp.lines) {
        const method = rpMethod(line.methodCode);
        if (!(Number(line.amount) > 0)) return 'Every method line needs an amount.';
        if (method.needsAccount && !line.accountId) return 'Choose which shop account received the money.';
        if (method.needsReference && !line.reference.trim()) return `${method.name} needs a reference.`;
        if (method.needsChequeInfo && (!line.chequeNumber.trim() || !line.chequeDueDate)) {
            return `${method.name} needs a number and a due date.`;
        }
    }

    if (work.leftover > 0) {
        return `${formatMoney(work.leftover)} is left over. Tick more invoices or lower the amount.`;
    }
    return '';
}

// ---------- save ----------

async function rpConfirm() {
    const work = rpWork();
    if (rpProblem(work) !== '' || rp.saving) return;

    const body = {
        customerId: Number(rp.customerId),
        invoices: work.picked.filter(i => i.pay > 0).map(i => ({
            debtId: i.debtId,
            amount: i.typed !== '' ? Number(i.typed) : null
        })),
        lines: rp.lines.map(l => {
            const method = rpMethod(l.methodCode);
            return {
                methodCode: l.methodCode,
                accountId: method.needsAccount && l.accountId ? Number(l.accountId) : null,
                amount: Number(l.amount),
                reference: method.needsReference ? l.reference.trim() : null,
                chequeNumber: method.needsChequeInfo ? l.chequeNumber.trim() : null,
                chequeDueDate: method.needsChequeInfo ? l.chequeDueDate : null
            };
        }),
        note: rp.note.trim() || null,
        idempotencyKey: rp.requestKey
    };

    rp.saving = true;
    rpRefresh();
    try {
        const result = await apiPost('/api/receipts', body);
        showReceiptDone(result, renderReceivePayment);
    } catch (error) {
        rp.saving = false;
        rpRefresh();
        if (error.code !== 'CANCELLED') showError(error);
    }
}

// The acknowledgement with no payment: all of this customer's open invoices
function rpPrintAcknowledgement() {
    const customer = rp.customers.find(c => String(c.customerId) === String(rp.customerId));
    if (!customer || rp.invoices.length === 0) {
        toast('Pick a customer with open invoices first.', 'warning');
        return;
    }
    printOpenDebtAcknowledgement(customer.name, rp.invoices);
}