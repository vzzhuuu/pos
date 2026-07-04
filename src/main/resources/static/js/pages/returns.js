function renderReturns() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Returns</h1>
            <input type="text" id="return-sale-code" placeholder="Enter sale code (e.g. 20260702-0001)" autocomplete="off"/>
            <button onclick="lookupSaleForReturn()">Find Sale</button>
        </div>
        <div id="return-details"></div>
    `;
}

async function lookupSaleForReturn() {
    const code = document.getElementById('return-sale-code').value.trim();
    if (!code) {
        alert('Please enter a sale code');
        return;
    }

    const allSales = await apiGet('/api/sales');
    const sale = allSales.find(s => s.saleCode === code);

    if (!sale) {
        document.getElementById('return-details').innerHTML = `<p>No sale found with code "${code}"</p>`;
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
