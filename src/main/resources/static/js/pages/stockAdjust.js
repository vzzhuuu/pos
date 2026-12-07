// Stock adjustments for one product. The page lists the batches that still have stock, and
// someone with ADJUST_STOCK can add or remove units from a batch for a reason (damaged, recount...).
// Stock only ever changes through purchases, sales and these adjustments.
let stockBatchesCache = new Map();   // id -> batch, so buttons only need the id
let stockHistoryPage = 0;
let stockHistoryTotalPages = 0;
let stockHistoryTotal = 0;
let stockHistoryRequest = 0;   // a counter, so a slow old answer can't overwrite a newer one

const adjustReasonLabels = {
    COUNT_CORRECTION: 'Count correction',
    DAMAGED: 'Damaged',
    EXPIRED: 'Expired',
    LOST: 'Lost',
    FOUND: 'Found',
    OTHER: 'Other'
};

const adjustReasonOptions = [
    { value: 'COUNT_CORRECTION', label: 'Count correction (add or remove)' },
    { value: 'DAMAGED', label: 'Damaged (remove)' },
    { value: 'EXPIRED', label: 'Expired (remove)' },
    { value: 'LOST', label: 'Lost (remove)' },
    { value: 'FOUND', label: 'Found (add)' },
    { value: 'OTHER', label: 'Other (add or remove, note needed)' }
];

// Returns a message when the form isn't acceptable, or '' when it is.
// Same rules as the server, so the person sees the problem straight away.
function adjustmentProblem(reason, change, note, quantityLeft) {
    if (change === null || !Number.isInteger(change)) return 'Enter a whole number';
    if (change === 0) return 'The change cannot be zero';
    if (['DAMAGED', 'EXPIRED', 'LOST'].includes(reason) && change > 0) {
        return 'This reason can only remove stock. Use a minus, for example -3';
    }
    if (reason === 'FOUND' && change < 0) return 'Found stock can only be added';
    if (change < 0 && -change > quantityLeft) {
        return `Only ${quantityLeft} left in this batch, so you cannot remove ${-change}`;
    }
    if (reason === 'OTHER' && !note.trim()) return 'A note is needed when the reason is Other';
    if (note.length > 255) return 'The note is too long (255 characters at most)';
    return '';
}

function manageStock(productId) {
    const product = productsCache.get(productId);
    const productName = product ? product.name : 'product';

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderProducts()">← Back to products</button>
            <h1>Stock for ${escapeHtml(productName)}</h1>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Received</th>
                    <th>Supplier</th>
                    <th>Expiry date</th>
                    <th>Status</th>
                    <th class="num">Bought</th>
                    <th class="num">Left</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="stock-batches-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>

        <h2 style="margin-top: 32px;">Adjustment history</h2>
        <table class="data-table">
            <thead>
                <tr>
                    <th>When</th>
                    <th>Batch</th>
                    <th class="num">Change</th>
                    <th>Reason</th>
                    <th>Note</th>
                    <th>By</th>
                </tr>
            </thead>
            <tbody id="stock-history-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>
        <div id="stock-history-pager" class="page-actions"></div>
    `;

    loadStockBatches(productId);
    loadStockHistory(productId, 0);
}

async function loadStockBatches(productId) {
    try {
        await loadNearExpiryDays();
        const batches = await apiGet(`/api/stock_adjustments/batches?productId=${productId}`);
        const tbody = document.getElementById('stock-batches-tbody');
        if (!tbody) return;
        stockBatchesCache = new Map(batches.map(b => [b.id, b]));

        if (batches.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7">No stock left in any batch. New stock comes in through a purchase.</td></tr>`;
            return;
        }

        tbody.innerHTML = batches.map(b => `
            <tr>
                <td>${escapeHtml(String(b.purchaseDate ?? '').slice(0, 10))}</td>
                <td>${escapeHtml(b.supplier?.name ?? 'N/A')}</td>
                <td>${b.expiryDate ? escapeHtml(String(b.expiryDate).slice(0, 10)) : '–'}</td>
                <td>${expiryStatusChip(b.expiryDate)}</td>
                <td class="num">${b.quantity}</td>
                <td class="num">${b.quantityRemaining}</td>
                <td><button class="btn-small" onclick="adjustBatch(${productId}, ${b.id})">Adjust</button></td>
            </tr>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

// Reopens with what was typed when the server or the checks refuse, like the Users form
async function adjustBatch(productId, batchId) {
    const batch = stockBatchesCache.get(batchId);
    if (!batch) return;
    const unit = batch.product?.unit ?? 'units';

    let values = { reason: 'COUNT_CORRECTION', quantityChange: null, note: '' };
    let errorMessage = '';
    while (true) {
        const input = await formDialog({
            title: 'Adjust stock',
            submitText: 'Save adjustment',
            intro: `${batch.product?.name ?? 'Product'}: ${batch.quantityRemaining} ${unit} left in this batch. ` +
                `Use a minus to remove stock, for example -3.`,
            errorMessage,
            fields: [
                { name: 'reason', label: 'Reason', type: 'select', required: true, value: values.reason, options: adjustReasonOptions },
                { name: 'quantityChange', label: `Change (${unit})`, type: 'number', required: true, step: '1', value: values.quantityChange },
                { name: 'note', label: 'Note (needed for "Other")', type: 'textarea', value: values.note }
            ]
        });
        if (!input) return;
        values = input;

        const problem = adjustmentProblem(input.reason, input.quantityChange, input.note, batch.quantityRemaining);
        if (problem) {
            errorMessage = problem;
            continue;
        }
        try {
            await apiPost('/api/stock_adjustments', {
                batchId,
                quantityChange: input.quantityChange,
                reason: input.reason,
                note: input.note
            });
            toast('Stock adjusted');
            loadStockBatches(productId);
            loadStockHistory(productId, 0);
            return;
        } catch (error) {
            errorMessage = error.message;
        }
    }
}

async function loadStockHistory(productId, page = 0) {
    const thisRequest = ++stockHistoryRequest;
    try {
        const result = await apiGet(
            `/api/stock_adjustments/history?productId=${productId}&page=${page}&size=20`);
        if (thisRequest !== stockHistoryRequest) return;
        const tbody = document.getElementById('stock-history-tbody');
        if (!tbody) return;   // the person already left this page
        stockHistoryPage = result.page;
        stockHistoryTotalPages = result.totalPages;
        stockHistoryTotal = result.totalElements;

        if (result.content.length === 0) {
            tbody.innerHTML = `<tr><td colspan="6">No adjustments yet for this product.</td></tr>`;
        } else {
            tbody.innerHTML = result.content.map(a => {
                const batch = a.batchId === null
                    ? '–'
                    : `${String(a.batchReceived ?? '').slice(0, 10)}${a.supplierName ? ' · ' + a.supplierName : ''}`;
                const change = a.quantityChange > 0 ? `+${a.quantityChange}` : String(a.quantityChange);
                return `
                    <tr>
                        <td>${escapeHtml(String(a.date ?? '').replace('T', ' ').slice(0, 16))}</td>
                        <td>${escapeHtml(batch)}</td>
                        <td class="num">${change}</td>
                        <td>${escapeHtml(adjustReasonLabels[a.reason] ?? a.reason ?? '')}</td>
                        <td>${escapeHtml(a.note ?? '')}</td>
                        <td>${escapeHtml(a.username ?? '')}</td>
                    </tr>`;
            }).join('');
        }
        renderStockHistoryPager(productId);
    } catch (error) {
        showError(error);
    }
}

function renderStockHistoryPager(productId) {
    const pager = document.getElementById('stock-history-pager');
    if (!pager) return;
    if (stockHistoryTotalPages <= 1) {
        pager.innerHTML = `<span class="muted">${stockHistoryTotal} adjustment${stockHistoryTotal === 1 ? '' : 's'}</span>`;
        return;
    }
    pager.innerHTML = `
        <button class="btn-secondary" ${stockHistoryPage === 0 ? 'disabled' : ''}
                onclick="loadStockHistory(${productId}, ${stockHistoryPage - 1})">Previous</button>
        <span class="muted">Page ${stockHistoryPage + 1} of ${stockHistoryTotalPages} · ${stockHistoryTotal} adjustments</span>
        <button class="btn-secondary" ${stockHistoryPage >= stockHistoryTotalPages - 1 ? 'disabled' : ''}
                onclick="loadStockHistory(${productId}, ${stockHistoryPage + 1})">Next</button>`;
}