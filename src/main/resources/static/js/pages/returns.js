function renderReturns() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Returns</h1>
        </div>
        <div class="page-actions">
            <label style="margin: 0;">Sale date</label>
            <input type="date" id="return-sale-date" style="max-width: 170px; margin: 0;"/>
            <label style="margin: 0;">Sale number</label>
            <input type="number" id="return-sale-number" placeholder="e.g. 1" min="1"
                   style="max-width: 110px; margin: 0;"
                   onkeydown="if(event.key === 'Enter') lookupSaleForReturn()"/>
            <button onclick="lookupSaleForReturn()">Find sale</button>
        </div>
        <div id="return-details"></div>
    `;

    document.getElementById('return-sale-date').valueAsDate = new Date();
}

async function lookupSaleForReturn() {
    const dateValue = document.getElementById('return-sale-date').value;
    const numberValue = document.getElementById('return-sale-number').value;

    if (!dateValue || !numberValue) {
        toast('Pick a date and enter a sale number', 'warning');
        return;
    }

    const dateCode = dateValue.replace(/-/g, '');
    const paddedNumber = String(numberValue).padStart(4, '0');
    const fullCode = `${dateCode}-${paddedNumber}`;

    try {
        let sale;
        try {
            sale = await apiGet(`/api/sales/by-code/${encodeURIComponent(fullCode)}`);
        } catch (lookupError) {
            document.getElementById('return-details').innerHTML =
                `<div class="banner banner-warning">No sale found with code ${escapeHtml(fullCode)}</div>`;
            return;
        }

        const info = await apiGet(`/api/sales/${sale.id}/return-info`);
        renderReturnInfo(info);
    } catch (error) {
        showError(error);
    }
}

function renderReturnInfo(info) {
    const detailsDiv = document.getElementById('return-details');

    detailsDiv.innerHTML = `
        <h2>Sale ${escapeHtml(info.saleCode)}</h2>
        <p>Customer: ${escapeHtml(info.customer)} &nbsp;|&nbsp; Date: ${escapeHtml(info.saleDate)}</p>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th class="num">Qty sold</th>
                    <th class="num">Unit price</th>
                    <th>Batch expiry</th>
                    <th>Stock</th>
                    <th>Return qty</th>
                    <th>Reason</th>
                    <th></th>
                </tr>
            </thead>
            <tbody>
                ${info.items.map(item => `
                    <tr>
                        <td>${escapeHtml(item.productName)}</td>
                        <td class="num">${item.quantitySold}</td>
                        <td class="num">${formatMoney(item.unitPrice)}</td>
                        <td>${escapeHtml(item.batchExpiryDate || 'N/A')}</td>
                        <td>
                            ${item.wouldRestock
        ? '<span class="chip chip-success">Will restock</span>'
        : '<span class="chip chip-danger">Won\'t restock: ' + (item.expiredAtTimeOfSale ? 'expired at time of sale' : 'expired now') + '</span>'}
                        </td>
                        <td><input type="number" id="return-qty-${item.saleItemId}" min="1" max="${item.quantitySold}" value="1" style="width:70px; margin:0;"/></td>
                        <td><input type="text" id="return-reason-${item.saleItemId}" placeholder="Reason" style="width:160px; margin:0;"/></td>
                        <td><button class="btn-small" onclick="confirmReturn(${item.saleItemId})">Process return</button></td>
                    </tr>
                `).join('')}
            </tbody>
        </table>
    `;
}

async function confirmReturn(saleItemId) {
    const qty = parseInt(document.getElementById(`return-qty-${saleItemId}`).value);
    const reason = document.getElementById(`return-reason-${saleItemId}`).value || 'No reason provided';

    if (!qty || qty <= 0) {
        toast('Enter a valid return quantity', 'warning');
        return;
    }

    const ok = await confirmDialog({
        title: 'Process return',
        message: `Return ${qty} unit(s)? This cannot be undone.`,
        confirmText: 'Process return'
    });
    if (!ok) return;

    try {
        await apiPost('/api/sales/return', {
            saleItemId: saleItemId,
            returnQuantity: qty,
            reason: reason
        });
        toast('Return processed');
        renderReturns();
    } catch (error) {
        showError(error);
    }
}