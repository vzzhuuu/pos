const API_BASE = 'http://localhost:8080';

async function apiGet(endpoint) {
    const response = await fetch(`${API_BASE}${endpoint}`, {
        credentials: 'include'
    });
    if (response.status === 403 || response.status === 401) {
        handleSessionExpired();
        throw new Error('session expired');
    }
    const result = await response.json();
    if (!response.ok) {
        throw new Error(result.error || 'Request failed');
    }
    return result;
}

async function apiPost(endpoint, data) {
    const response = await fetch(`${API_BASE}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify(data)
    });
    if (response.status === 403 || response.status === 401) {
        handleSessionExpired();
        throw new Error('session expired');
    }
    const result = await response.json();
    if (!response.ok) {
        throw new Error(result.error || 'Request failed');
    }
    return result;
}

async function apiPut(endpoint, data) {
    const response = await fetch(`${API_BASE}${endpoint}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify(data)
    });
    if (response.status === 403 || response.status === 401) {
        handleSessionExpired();
        throw new Error('session expired');
    }
    const result = await response.json();
    if (!response.ok) {
        throw new Error(result.error || 'Request failed');
    }
    return result;
}

async function apiDelete(endpoint) {
    const response = await fetch(`${API_BASE}${endpoint}`, {
        method: 'DELETE',
        credentials: 'include'
    });
    if (response.status === 403 || response.status === 401) {
        handleSessionExpired();
        throw new Error('session expired');
    }
    if (!response.ok) {
        const result = await response.json().catch(() => ({}));
        throw new Error(result.error || 'Request failed');
    }
}

function renderAndPrintReceipt(customerName, date, items, total) {
    const receiptHtml = `
        <html>
        <head>
            <title>Receipt</title>
            <style>
                @page { size: 148mm 210mm portrait; margin: 8mm; }
                body { font-family: 'Courier New', monospace; font-size: 10px; color: #000; }
                .receipt-header { display: flex; justify-content: space-between; margin-bottom: 4px; }
                table { width: 100%; border-collapse: collapse; margin-top: 8px; }
                th, td { text-align: left; padding: 1px 2px; font-size: 9px; }
                .right { text-align: right; }
                hr { border: none; border-top: 1px dashed #000; margin: 6px 0; }
                .total-row td { font-weight: bold; font-size: 11px; border-top: 1px solid #000; padding-top: 4px; }
                tr { page-break-inside: avoid; }
            </style>
        </head>
        <body>
            <div class="receipt-header">
                <span>Customer: ${customerName}</span>
                <span>${date}</span>
            </div>
            <hr/>
            <table>
                <thead>
                    <tr>
                        <th>#</th>
                        <th>Product</th>
                        <th class="right">Qty</th>
                        <th>Unit</th>
                        <th class="right">Discount</th>
                        <th class="right">Subtotal</th>
                    </tr>
                </thead>
                <tbody>
                    ${items.map((item, index) => `
                        <tr>
                            <td>${index + 1}</td>
                            <td>${item.name}</td>
                            <td class="right">${item.qty}</td>
                            <td>${item.unit}</td>
                            <td class="right">${item.discount.toLocaleString()}</td>
                            <td class="right">${item.subtotal.toLocaleString()}</td>
                        </tr>
                    `).join('')}
                    <tr class="total-row">
                        <td colspan="5">Total</td>
                        <td class="right">${total.toLocaleString()}</td>
                    </tr>
                </tbody>
            </table>
        </body>
        </html>
    `;

    const printWindow = window.open('', '_blank');
    printWindow.document.write(receiptHtml);
    printWindow.document.close();
    printWindow.print();
}

function handleSearchKeydown(event, inputId, resultsId) {
    const resultsDiv = document.getElementById(resultsId);
    const items = resultsDiv.querySelectorAll('.search-result-item');
    if (items.length === 0) return;

    let currentIndex = Array.from(items).findIndex(item => item.classList.contains('highlighted'));

    if (event.key === 'ArrowDown') {
        event.preventDefault();
        currentIndex = (currentIndex + 1) % items.length;
        highlightItem(items, currentIndex);
    } else if (event.key === 'ArrowUp') {
        event.preventDefault();
        currentIndex = currentIndex <= 0 ? items.length - 1 : currentIndex - 1;
        highlightItem(items, currentIndex);
    } else if (event.key === 'Enter') {
        event.preventDefault();
        if (currentIndex >= 0) {
            items[currentIndex].click();
        }
    } else if (event.key === 'Escape') {
        resultsDiv.innerHTML = '';
    }
}

function highlightItem(items, index) {
    items.forEach(item => item.classList.remove('highlighted'));
    items[index].classList.add('highlighted');
    items[index].scrollIntoView({ block: 'nearest' });
}

// Always shows 2 decimals, even for whole numbers - used for discounts
function formatDiscount(value) {
    return Number(value || 0).toFixed(2);
}

// Only trims to 2 decimals if needed, otherwise shows the number as-is
function formatMoney(value) {
    const num = Number(value || 0);
    return num % 1 === 0 ? num.toString() : num.toFixed(2);
}