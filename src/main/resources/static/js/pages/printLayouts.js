// The built-in printed layouts for payments. Each one is a plain function:
//   (data, shop) -> HTML text. No fetching, no printing, no page state.
// Registered by name so a plug-in or custom build can swap any of them (see printing.js).
//
//   'receipt'               data = the receipt from GET /api/receipts/{id}
//   'partAcknowledgement'   data = the same receipt, when money is still owed after it
//   'openAcknowledgement'   data = { customerName, date, invoices } with all open invoices of one customer

function receiptLayout(d, shop) {
    const invoiceRows = d.invoices.map(i => `
        <tr>
            <td>${escapeHtml(i.saleCode)}${i.earlierReceipts.length
        ? `<div class="small">Earlier receipts: ${i.earlierReceipts.map(escapeHtml).join(', ')}</div>` : ''}</td>
            <td>${formatDocDate(i.saleDate)}</td>
            <td class="num">${formatMoney(i.total)}</td>
            <td class="num">${formatMoney(i.paidBefore)}</td>
            <td class="num">${formatMoney(i.paidNow)}</td>
            <td class="num">${formatMoney(i.remainingAfter)}</td>
        </tr>`).join('');

    const methodRows = d.methods.map(m => {
        const account = [m.account, m.bankName, m.accountNumber].filter(Boolean).map(escapeHtml).join(' · ');
        return `
        <tr>
            <td>${escapeHtml(m.method)}</td>
            <td>${account || '-'}</td>
            <td>${escapeHtml(m.reference || '-')}</td>
            <td>${escapeHtml(m.chequeNumber || '-')}</td>
            <td>${formatDocDate(m.chequeDueDate) || '-'}</td>
            <td class="num">${formatMoney(m.amount)}</td>
        </tr>`;
    }).join('');

    return `
        <div class="shop">${escapeHtml(shop)}</div>
        <h1>Payment Receipt${d.status === 'REVERSED' ? '<span class="stamp">VOIDED</span>' : ''}</h1>
        <table class="meta">
            <tr><td>Receipt</td><td><strong>${escapeHtml(d.receiptNumber)}</strong></td></tr>
            <tr><td>Date</td><td>${formatDocDate(d.paidAt)}</td></tr>
            <tr><td>Customer</td><td>${escapeHtml(d.customerName || '')}</td></tr>
            <tr><td>Recorded by</td><td>${escapeHtml(d.createdBy || '')}</td></tr>
        </table>

        <h2>Invoices paid</h2>
        <table>
            <thead><tr><th>Invoice</th><th>Date</th><th class="num">Total</th><th class="num">Paid before</th>
                <th class="num">Paid now</th><th class="num">Left after</th></tr></thead>
            <tbody>${invoiceRows}
                <tr class="total"><td colspan="4">Total</td>
                    <td class="num">${formatMoney(sumOf(d.invoices, i => i.paidNow))}</td>
                    <td class="num">${formatMoney(d.remainingAfter)}</td></tr>
            </tbody>
        </table>

        <h2>How it was paid</h2>
        <table>
            <thead><tr><th>Method</th><th>Shop account</th><th>Reference</th><th>Cheque / giro no.</th>
                <th>Due</th><th class="num">Amount</th></tr></thead>
            <tbody>${methodRows}
                <tr class="total"><td colspan="5">Total received</td><td class="num">${formatMoney(d.total)}</td></tr>
            </tbody>
        </table>
        ${d.note ? `<p>Note: ${escapeHtml(d.note)}</p>` : ''}

        <div class="sign"><div>Received by (staff)</div><div>Customer</div></div>`;
}

function partAcknowledgementLayout(d, shop) {
    return acknowledgementLayout({
        shop, title: 'Debt Acknowledgement (Part Payment)',
        meta: [['Receipt', d.receiptNumber], ['Date', formatDocDate(d.paidAt)], ['Customer', d.customerName || '']],
        rows: d.invoices.map(i => ({
            code: i.saleCode, date: i.saleDate, total: i.total,
            paid: Number(i.paidBefore) + Number(i.paidNow), remaining: i.remainingAfter
        })),
        summary: [['Total billed', sumOf(d.invoices, i => i.total)], ['Received on this receipt', d.total],
            ['Still owed', d.remainingAfter]],
        statement: `I, ${d.customerName || 'the customer'}, acknowledge that after this payment I still owe `
            + `${shop || 'the shop'} ${formatMoney(d.remainingAfter)} for the invoices listed above.`,
        staff: d.createdBy || ''
    });
}

function openAcknowledgementLayout(d, shop) {
    const owed = sumOf(d.invoices, i => i.remaining);
    return acknowledgementLayout({
        shop, title: 'Debt Acknowledgement',
        meta: [['Date', formatDocDate(d.date)], ['Customer', d.customerName]],
        rows: d.invoices.map(i => ({ code: i.saleCode, date: i.saleDate, total: i.total, paid: i.paid, remaining: i.remaining })),
        summary: [['Total owed', owed]],
        statement: `I, ${d.customerName}, acknowledge that I owe ${shop || 'the shop'} ${formatMoney(owed)} `
            + 'for the invoices listed above.',
        staff: null
    });
}

// The shared shape of both acknowledgements. Only used by the two layouts above.
function acknowledgementLayout({ shop, title, meta, rows, summary, statement, staff }) {
    const tableRows = rows.map(r => `
        <tr>
            <td>${escapeHtml(r.code)}</td>
            <td>${formatDocDate(r.date)}</td>
            <td class="num">${formatMoney(r.total)}</td>
            <td class="num">${formatMoney(r.paid)}</td>
            <td class="num">${formatMoney(r.remaining)}</td>
        </tr>`).join('');
    return `
        <div class="shop">${escapeHtml(shop)}</div>
        <h1>${escapeHtml(title)}</h1>
        <table class="meta">${meta.map(([label, value]) =>
        `<tr><td>${escapeHtml(label)}</td><td><strong>${escapeHtml(value)}</strong></td></tr>`).join('')}</table>
        <table>
            <thead><tr><th>Invoice</th><th>Date</th><th class="num">Total</th><th class="num">Paid so far</th>
                <th class="num">Still owed</th></tr></thead>
            <tbody>${tableRows}</tbody>
        </table>
        <table class="meta">${summary.map(([label, value]) =>
        `<tr><td>${escapeHtml(label)}</td><td class="num"><strong>${formatMoney(value)}</strong></td></tr>`).join('')}</table>
        <p class="statement">${escapeHtml(statement)}</p>
        <div class="sign"><div>Customer</div>${staff === null ? '' : `<div>Staff${staff ? ': ' + escapeHtml(staff) : ''}</div>`}</div>`;
}

registerBasePrintLayout('receipt', receiptLayout);
registerBasePrintLayout('partAcknowledgement', partAcknowledgementLayout);
registerBasePrintLayout('openAcknowledgement', openAcknowledgementLayout);