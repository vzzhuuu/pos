// What happens when someone clicks Print: fetch the data, ask the registry for the layout, print.
// The look of the page itself is in printLayouts.js (and can be swapped, see printing.js).

async function printReceipt(paymentId) {
    try {
        const [detail, shop] = await Promise.all([apiGet(`/api/receipts/${paymentId}`), printShopName()]);
        printHtml('Receipt ' + detail.receiptNumber, printLayout('receipt')(detail, shop));
    } catch (error) {
        showError(error);
    }
}

// The signed acknowledgement after a part payment. Only makes sense when money is still owed.
async function printPartPaymentAcknowledgement(paymentId) {
    try {
        const [detail, shop] = await Promise.all([apiGet(`/api/receipts/${paymentId}`), printShopName()]);
        if (Number(detail.remainingAfter) <= 0) {
            toast('Nothing is still owed after this receipt, so there is nothing to acknowledge.', 'warning');
            return;
        }
        printHtml('Debt acknowledgement ' + detail.receiptNumber, printLayout('partAcknowledgement')(detail, shop));
    } catch (error) {
        showError(error);
    }
}

// The acknowledgement with no payment. invoices: the open invoices of one customer,
// as the Receive Payment page has them.
async function printOpenDebtAcknowledgement(customerName, invoices) {
    const shop = await printShopName();
    const data = { customerName, date: new Date().toISOString(), invoices };
    printHtml('Debt acknowledgement', printLayout('openAcknowledgement')(data, shop));
}

// After a payment is recorded: shows the receipt number and offers the printouts.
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
