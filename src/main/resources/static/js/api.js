const API_BASE = 'http://localhost:8080';

// Error thrown by every API call. code is one of the backend's codes
// (NOT_SIGNED_IN, APPROVAL_REQUIRED, FORBIDDEN, BAD_CREDENTIALS) or CANCELLED / null.
class ApiError extends Error {
    constructor(message, status, code) {
        super(message);
        this.status = status;
        this.code = code || null;
    }
}

// One place that makes every request and decides what each failure means:
//   401            -> session expired: back to login (except for the login call itself)
//   403 APPROVAL_REQUIRED -> ask a manager for a PIN and retry once with `approval` in the body
//   403 / 400 / other     -> throw an ApiError with the server's message
async function request(method, endpoint, data, options = {}) {
    const init = { method, credentials: 'include', headers: {} };
    if (data !== undefined) {
        init.headers['Content-Type'] = 'application/json';
        init.body = JSON.stringify(data);
    }

    const response = await fetch(`${API_BASE}${endpoint}`, init);

    let result = null;
    const text = await response.text();
    if (text) {
        try { result = JSON.parse(text); } catch (e) { result = null; }
    }

    if (response.ok) return result;

    const message = (result && result.error) || 'Request failed';
    const code = result && result.code;

    if (response.status === 401 && !options.skipSessionExpired) {
        handleSessionExpired();
        throw new ApiError('Your session has expired. Please sign in again.', 401, 'NOT_SIGNED_IN');
    }

    // A manager's PIN can fix this. Only possible when we have a JSON body to attach it to.
    const canAskApproval = code === 'APPROVAL_REQUIRED' && data !== undefined && !options.noApproval;
    if (canAskApproval) {
        let approvalError = '';
        while (true) {
            const approval = await askApproval(message, approvalError);
            if (!approval) throw new ApiError('Cancelled', 403, 'CANCELLED');
            try {
                return await request(method, endpoint, { ...data, approval }, { ...options, noApproval: true });
            } catch (error) {
                // Wrong PIN, unknown approver, locked out -> ask again with the reason shown.
                // Any other error (e.g. not enough stock) is final and goes back to the caller.
                if (error.code === 'APPROVAL_FAILED') {
                    approvalError = error.message;
                    continue;
                }
                throw error;
            }
        }
    }

    throw new ApiError(message, response.status, code);
}

function apiGet(endpoint) { return request('GET', endpoint); }
function apiPost(endpoint, data, options) { return request('POST', endpoint, data, options); }
function apiPut(endpoint, data, options) { return request('PUT', endpoint, data, options); }
function apiDelete(endpoint) { return request('DELETE', endpoint); }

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
                <span>Customer: ${escapeHtml(customerName)}</span>
                <span>${escapeHtml(date)}</span>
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
                            <td>${escapeHtml(item.name)}</td>
                            <td class="right">${item.qty}</td>
                            <td>${escapeHtml(item.unit)}</td>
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

// Grouped with commas (15,000), and only shows decimals when there are some
function formatMoney(value) {
    const num = Number(value || 0);
    return num.toLocaleString('en-US', {
        minimumFractionDigits: num % 1 === 0 ? 0 : 2,
        maximumFractionDigits: 2
    });
}
