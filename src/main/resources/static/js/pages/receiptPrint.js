// Printouts for payments, following the owner's spec:
//   1. the receipt (RCV number): part A invoices, part B how it was paid
//   2. the signed debt acknowledgement after a part payment (only when money is still owed)
//   3. the debt acknowledgement with no payment (all open invoices of one customer)
// Everything opens the browser's print dialog, which can also "Save as PDF".

const DOC_MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

// The owner's date format for anything printed: 27Nov2026
function formatDocDate(value) {
    if (!value) return '';
    const [year, month, day] = String(value).slice(0, 10).split('-');
    if (!year || !month || !day) return '';
    return `${day}${DOC_MONTHS[Number(month) - 1]}${year}`;
}

const PRINT_CSS = `
    @page { size: A4 portrait; margin: 14mm; }
    body { font-family: Arial, sans-serif; font-size: 12px; color: #000; }
    .shop { font-size: 14px; font-weight: bold; }
    h1 { font-size: 18px; margin: 2px 0 10px; }
    h2 { font-size: 13px; margin: 14px 0 2px; }
    table { width: 100%; border-collapse: collapse; margin: 4px 0 8px; }
    th, td { border-bottom: 1px solid #999; padding: 4px 6px; text-align: left; vertical-align: top; }
    th { background: #eee; }
    .num { text-align: right; white-space: nowrap; }
    .total td { font-weight: bold; border-top: 2px solid #000; }
    .meta { width: auto; }
    .meta td { border: 0; padding: 1px 14px 1px 0; }
    .small { font-size: 10px; color: #444; }
    .stamp { border: 2px solid #b00; color: #b00; font-weight: bold; padding: 2px 8px; display: inline-block; margin-left: 12px; }
    .statement { margin: 14px 0; line-height: 1.5; }
    .sign { display: flex; gap: 40px; margin-top: 64px; }
    .sign div { flex: 1; border-top: 1px solid #000; padding-top: 4px; text-align: center; }
`;

// Prints a finished HTML document from a hidden frame, so no pop-up can be blocked.
function printHtml(title, body) {
    const frame = document.createElement('iframe');
    frame.style.cssText = 'position: fixed; right: 0; bottom: 0; width: 0; height: 0; border: 0;';
    document.body.appendChild(frame);
    const doc = frame.contentWindow.document;
    doc.open();
    doc.write(`<html><head><title>${escapeHtml(title)}</title><style>${PRINT_CSS}</style></head><body>${body}</body></html>`);
    doc.close();
    frame.contentWindow.onafterprint = () => frame.remove();
    setTimeout(() => { frame.contentWindow.focus(); frame.contentWindow.print(); }, 150);
    setTimeout(() => frame.remove(), 120000);   // in case the print dialog never reports back
}

async function printShopName() {
    try {
        const settings = await apiGet('/api/settings');
        return (settings[0] && settings[0].shopName) || '';
    } catch (error) {
        return '';   // a printout without the shop name is better than none
    }
}

function sumOf(list, pick) {
    return list.reduce((sum, item) => sum + Number(pick(item) || 0), 0);
}

// ---------- 1. the receipt ----------

async function printReceipt(paymentId) {
    try {
        const [detail, shop] = await Promise.all([apiGet(`/api/receipts/${paymentId}`), printShopName()]);
        printHtml('Receipt ' + detail.receiptNumber, receiptBody(detail, shop));
    } catch (error) {
        showError(error);
    }
}

function receiptBody(d, shop) {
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

// ---------- 2. signed acknowledgement after a part payment ----------

async function printPartPaymentAcknowledgement(paymentId) {
    try {
        const [d, shop] = await Promise.all([apiGet(`/api/receipts/${paymentId}`), printShopName()]);
        if (Number(d.remainingAfter) <= 0) {
            toast('Nothing is still owed after this receipt, so there is nothing to acknowledge.', 'warning');
            return;
        }
        const rows = d.invoices.map(i => ({
            code: i.saleCode, date: i.saleDate, total: i.total,
            paid: Number(i.paidBefore) + Number(i.paidNow), remaining: i.remainingAfter
        }));
        printHtml('Debt acknowledgement ' + d.receiptNumber, acknowledgementBody({
            shop, title: 'Debt Acknowledgement (Part Payment)',
            meta: [['Receipt', d.receiptNumber], ['Date', formatDocDate(d.paidAt)], ['Customer', d.customerName || '']],
            rows,
            summary: [['Total billed', sumOf(d.invoices, i => i.total)], ['Received on this receipt', d.total],
                ['Still owed', d.remainingAfter]],
            statement: `I, ${d.customerName || 'the customer'}, acknowledge that after this payment I still owe `
                + `${shop || 'the shop'} ${formatMoney(d.remainingAfter)} for the invoices listed above.`,
            staff: d.createdBy || ''
        }));
    } catch (error) {
        showError(error);
    }
}

// ---------- 3. acknowledgement with no payment ----------

// invoices: the open invoices of one customer, as the Receive Payment page has them
async function printOpenDebtAcknowledgement(customerName, invoices) {
    const shop = await printShopName();
    const owed = sumOf(invoices, i => i.remaining);
    printHtml('Debt acknowledgement', acknowledgementBody({
        shop, title: 'Debt Acknowledgement',
        meta: [['Date', formatDocDate(new Date().toISOString())], ['Customer', customerName]],
        rows: invoices.map(i => ({ code: i.saleCode, date: i.saleDate, total: i.total, paid: i.paid, remaining: i.remaining })),
        summary: [['Total owed', owed]],
        statement: `I, ${customerName}, acknowledge that I owe ${shop || 'the shop'} ${formatMoney(owed)} `
            + 'for the invoices listed above.',
        staff: null
    }));
}

function acknowledgementBody({ shop, title, meta, rows, summary, statement, staff }) {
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

// ---------- after a payment is recorded ----------

// Replaces the plain toast: shows the receipt number and offers the printouts.
// onClose runs when the dialog goes away (the page uses it to start fresh).
function showReceiptDone(result, onClose) {
    const stillOwed = sumOf(result.invoices, i => i.remaining);
    const modal = openModal({
        title: 'Payment recorded',
        bodyHtml: `
            <p>Receipt <strong>${escapeHtml(result.receiptNumber)}</strong> for ${formatMoney(result.total)}.</p>
            ${stillOwed > 0 ? `<p>${formatMoney(stillOwed)} is still owed on these invoices.</p>` : ''}
            <div class="modal-actions">
                <button type="button" class="btn-secondary" data-act="receipt">Print receipt</button>
                ${stillOwed > 0 ? '<button type="button" class="btn-secondary" data-act="ack">Print debt acknowledgement</button>' : ''}
                <button type="button" data-act="done">Done</button>
            </div>`,
        onCancel: onClose
    });
    modal.box.querySelector('[data-act="receipt"]').onclick = () => printReceipt(result.paymentId);
    const ack = modal.box.querySelector('[data-act="ack"]');
    if (ack) ack.onclick = () => printPartPaymentAcknowledgement(result.paymentId);
    modal.box.querySelector('[data-act="done"]').onclick = () => { modal.close(); onClose(); };
}