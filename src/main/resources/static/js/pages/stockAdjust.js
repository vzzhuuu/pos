// Stock adjustments for one product. The page lists the batches that still have stock, and
// someone with ADJUST_STOCK can add or remove units from a batch for a reason (damaged, recount...).
// Stock only ever changes through purchases, sales and these adjustments.
let stockBatchesCache = new Map();   // id -> batch, so buttons only need the id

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
                    <th class="num">Bought</th>
                    <th class="num">Left</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="stock-batches-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadStockBatches(productId);
}

async function loadStockBatches(productId) {
    try {
        const batches = await apiGet(`/api/stock_adjustments/batches?productId=${productId}`);
        const tbody = document.getElementById('stock-batches-tbody');
        if (!tbody) return;
        stockBatchesCache = new Map(batches.map(b => [b.id, b]));

        if (batches.length === 0) {
            tbody.innerHTML = `<tr><td colspan="6">No stock left in any batch. New stock comes in through a purchase.</td></tr>`;
            return;
        }

        tbody.innerHTML = batches.map(b => `
            <tr>
                <td>${escapeHtml(String(b.purchaseDate ?? '').slice(0, 10))}</td>
                <td>${escapeHtml(b.supplier?.name ?? 'N/A')}</td>
                <td>${b.expiryDate ? escapeHtml(String(b.expiryDate).slice(0, 10)) : '–'}</td>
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
            return;
        } catch (error) {
            errorMessage = error.message;
        }
    }
}