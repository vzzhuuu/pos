function renderReturns() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Returns</h1>
            <label>Sale Date</label>
            <input type="date" id="return-sale-date"/>

            <label>Sale Number</label>
            <input type="number" id="return-sale-number" placeholder="e.g. 1" min="1"/>

            <button onclick="lookupSaleForReturn()">Find Sale</button>
        </div>
        <div id="return-details"></div>
    `;

    document.getElementById('return-sale-date').valueAsDate = new Date();
}

async function lookupSaleForReturn() {
    const dateValue = document.getElementById('return-sale-date').value;
    const numberValue = document.getElementById('return-sale-number').value;

    if (!dateValue || !numberValue) {
        alert('Please select a date and enter a sale number');
        return;
    }

    const dateCode = dateValue.replace(/-/g, '');
    const paddedNumber = String(numberValue).padStart(4, '0');
    const fullCode = `${dateCode}-${paddedNumber}`;

    const allSales = await apiGet('/api/sales');
    const sale = allSales.find(s => s.saleCode === fullCode);

    if (!sale) {
        document.getElementById('return-details').innerHTML = `<p>No sale found with code "${fullCode}"</p>`;
        return;
    }

    const info = await apiGet(`/api/sales/${sale.id}/return-info`);
    renderReturnInfo(info);
}

function renderReturnInfo(info) {
    const detailsDiv = document.getElementById('return-details');

    detailsDiv.innerHTML = `
        <h2>Sale ${info.saleCode}</h2>
        <p>Customer: ${info.customer}</p>
        <p>Sale Date: ${info.saleDate}</p>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Product</th>
                    <th>Qty Sold</th>
                    <th>Unit Price</th>
                    <th>Batch Expiry</th>
                    <th>Status</th>
                    <th>Return Qty</th>
                    <th>Reason</th>
                    <th>Action</th>
                </tr>
            </thead>
            <tbody>
                ${info.items.map(item => `
                    <tr>
                        <td>${item.productName}</td>
                        <td>${item.quantitySold}</td>
                        <td>${item.unitPrice}</td>
                        <td>${item.batchExpiryDate || 'N/A'}</td>
                        <td>
                            ${item.wouldRestock
                                ? '<span style="color:green">Will restock</span>'
                                : '<span style="color:red">Won\'t restock - ' + (item.expiredAtTimeOfSale ? 'EXPIRED AT TIME OF SALE!' : 'expired now') + '</span>'}
                        </td>
                        <td><input type="number" id="return-qty-${item.saleItemId}" min="1" max="${item.quantitySold}" value="1" style="width:60px"/></td>
                        <td><input type="text" id="return-reason-${item.saleItemId}" placeholder="Reason" style="width:120px"/></td>
                        <td><button onclick="confirmReturn(${item.saleItemId})">Process Return</button></td>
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
        alert('Please enter a valid return quantity');
        return;
    }

    if (!confirm(`Process return of ${qty} unit(s)? This action cannot be undone.`)) {
        return;
    }

    try {
        await apiPost('/api/sales/return', {
            saleItemId: saleItemId,
            returnQuantity: qty,
            reason: reason
        });
        alert('Return processed!');
        renderReturns();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}
