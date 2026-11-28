// Filter dropdowns (customer / product / category / supplier) share one set of functions.
const REPORT_FILTERS = {
    customer: { endpoint: '/api/customers' },
    product:  { endpoint: '/api/products' },
    category: { endpoint: '/api/categories' },
    supplier: { endpoint: '/api/suppliers' }
};
const reportFilterCache = {};
let currentReportExport = null;

function reportDateString(date) {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

function filterBlock(kind, label, placeholder) {
    return `
        <label>${label}</label>
        <div class="search-wrapper">
            <input type="text" id="filter-${kind}-search" placeholder="${placeholder}"
                   style="width: 100%;"
                   oninput="searchReportFilter('${kind}', this.value)"
                   onkeydown="handleSearchKeydown(event, 'filter-${kind}-search', 'filter-${kind}-results')"
                   autocomplete="off"/>
            <div id="filter-${kind}-results" class="search-results-dropdown"></div>
        </div>
        <input type="hidden" id="filter-${kind}-id" value=""/>`;
}

function renderReports() {
    currentReportExport = null;
    const canSeeProfit = can('VIEW_COST');
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Reports</h1>
        </div>
        <div id="reports-container">
            <div id="reports-results-area">
                <div id="report-results">
                    <p class="muted">Pick a date range and click Run report.</p>
                </div>
            </div>

            <div id="reports-filters">
                <label>Date range</label>
                <div style="display:flex; gap:6px; flex-wrap:wrap; margin-bottom:8px;">
                    <button class="btn-small btn-secondary" onclick="setReportRange('today')">Today</button>
                    <button class="btn-small btn-secondary" onclick="setReportRange('week')">Last 7 days</button>
                    <button class="btn-small btn-secondary" onclick="setReportRange('month')">This month</button>
                </div>
                <label for="report-start">From</label>
                <input type="date" id="report-start"/>
                <label for="report-end">To</label>
                <input type="date" id="report-end"/>

                ${filterBlock('customer', 'Customer', 'All customers')}
                ${filterBlock('product', 'Product', 'All products')}
                ${filterBlock('category', 'Category', 'All categories')}
                ${filterBlock('supplier', 'Supplier', 'All suppliers')}

                <label for="filter-tax-status">Tax status</label>
                <select id="filter-tax-status">
                    <option value="">All</option>
                    <option value="true">Taxed</option>
                    <option value="false">Not taxed</option>
                </select>

                <label for="filter-payment-status">Payment status</label>
                <select id="filter-payment-status">
                    <option value="">All</option>
                    <option value="SETTLED">Settled</option>
                    <option value="PENDING">Pending</option>
                    <option value="PARTIAL">Partial</option>
                </select>

                <label for="group-by">Show as</label>
                <select id="group-by">
                    <option value="none">Every item sold</option>
                    <option value="product">Totals by product</option>
                    <option value="customer">Totals by customer</option>
                    ${canSeeProfit ? '<option value="profit">Profit by product</option>' : ''}
                </select>

                <button onclick="runReport()" style="margin-top:16px; width:100%;">Run report</button>
            </div>
        </div>
    `;
    setReportRange('month', false);
}

function setReportRange(range, run = true) {
    const today = new Date();
    const start = new Date(today);
    if (range === 'week') start.setDate(today.getDate() - 6);
    if (range === 'month') start.setDate(1);
    document.getElementById('report-start').value = reportDateString(start);
    document.getElementById('report-end').value = reportDateString(today);
    if (run) runReport();
}

async function searchReportFilter(kind, query) {
    const resultsDiv = document.getElementById(`filter-${kind}-results`);
    if (query.length < 1) {
        resultsDiv.innerHTML = '';
        document.getElementById(`filter-${kind}-id`).value = '';   // typing clears an earlier pick
        return;
    }
    try {
        reportFilterCache[kind] = await apiGet(REPORT_FILTERS[kind].endpoint);
    } catch (error) {
        showError(error);
        return;
    }
    const q = query.toLowerCase();
    const matches = reportFilterCache[kind].filter(x => x.name && x.name.toLowerCase().includes(q));

    resultsDiv.innerHTML = matches.length === 0
        ? `<div class="search-no-results">No matches</div>`
        : matches.map(x => `
            <div class="search-result-item" onclick="selectReportFilter('${kind}', ${x.id})">
                <span>${escapeHtml(x.name)}</span>
            </div>`).join('');
}

function selectReportFilter(kind, id) {
    const item = (reportFilterCache[kind] || []).find(x => x.id === id);
    if (!item) return;
    document.getElementById(`filter-${kind}-search`).value = item.name;
    document.getElementById(`filter-${kind}-id`).value = id;
    document.getElementById(`filter-${kind}-results`).innerHTML = '';
}

async function runReport() {
    const startDate = document.getElementById('report-start').value;
    const endDate = document.getElementById('report-end').value;
    if (!startDate || !endDate) {
        toast('Select both start and end dates', 'warning');
        return;
    }
    if (startDate > endDate) {
        toast('The start date is after the end date', 'warning');
        return;
    }
    const start = startDate + 'T00:00:00';
    const end = endDate + 'T23:59:59';
    const groupBy = document.getElementById('group-by').value;
    const rangeLabel = startDate === endDate ? startDate : `${startDate} to ${endDate}`;

    try {
        if (groupBy === 'profit') {
            const [rows, summary] = await Promise.all([
                apiGet(`/api/reports/profit-by-product?start=${start}&end=${end}`),
                apiGet(`/api/analytics/summary?start=${start}&end=${end}`)
            ]);
            renderProfitReport(rows, summary, rangeLabel);
            return;
        }

        const params = [`start=${start}`, `end=${end}`];
        const add = (name, id) => { const v = document.getElementById(id).value; if (v) params.push(`${name}=${v}`); };
        add('customerId', 'filter-customer-id');
        add('productId', 'filter-product-id');
        add('categoryId', 'filter-category-id');
        add('supplierId', 'filter-supplier-id');
        add('isTaxed', 'filter-tax-status');
        add('paymentStatus', 'filter-payment-status');

        const data = await apiGet(`/api/reports/filtered?${params.join('&')}`);
        if (groupBy === 'product') renderGroupedByProduct(data, rangeLabel);
        else if (groupBy === 'customer') renderGroupedByCustomer(data, rangeLabel);
        else renderRawResults(data, rangeLabel);
    } catch (error) {
        showError(error);
    }
}

// columns: [{label, type: 'text' | 'num' | 'money', total: true}]   rows: arrays of raw values
function showReportTable(columns, rows, rangeLabel, { banner = '', note = '', filename = 'report' } = {}) {
    const resultsDiv = document.getElementById('report-results');
    if (!resultsDiv) return;
    if (rows.length === 0) {
        currentReportExport = null;
        resultsDiv.innerHTML = `${banner}<p>No results for ${escapeHtml(rangeLabel)}</p>`;
        return;
    }

    const cell = (col, value) => {
        if (col.type === 'money') return `<td class="num">${formatMoney(value)}</td>`;
        if (col.type === 'num') return `<td class="num">${value}</td>`;
        return `<td>${escapeHtml(value ?? '')}</td>`;
    };
    const hasTotals = columns.some(c => c.total);
    const totalRow = hasTotals ? `
        <tfoot><tr>${columns.map((col, i) => {
        if (col.total) {
            const sum = rows.reduce((s, r) => s + Number(r[i] || 0), 0);
            return `<td class="num"><strong>${col.type === 'money' ? formatMoney(sum) : sum}</strong></td>`;
        }
        return i === 0 ? '<td><strong>Total</strong></td>' : '<td></td>';
    }).join('')}</tr></tfoot>` : '';

    resultsDiv.innerHTML = `
        ${banner}
        <div class="page-actions">
            <span class="muted">${rows.length} row${rows.length === 1 ? '' : 's'} · ${escapeHtml(rangeLabel)}</span>
            <span class="spacer"></span>
            <button class="btn-small btn-secondary" onclick="downloadReportCsv()">Download CSV</button>
        </div>
        <table class="data-table">
            <thead><tr>${columns.map(c => `<th${c.type !== 'text' ? ' class="num"' : ''}>${escapeHtml(c.label)}</th>`).join('')}</tr></thead>
            <tbody>${rows.map(r => `<tr>${columns.map((c, i) => cell(c, r[i])).join('')}</tr>`).join('')}</tbody>
            ${totalRow}
        </table>
        ${note ? `<p class="muted" style="margin-top:8px;">${escapeHtml(note)}</p>` : ''}
    `;
    currentReportExport = { columns, rows, filename: `${filename}-${rangeLabel.replace(/ /g, '')}.csv` };
}

const LINE_TOTAL_NOTE = 'Amounts are item line totals. Overall and customer discounts are applied to the whole sale, so they are not included here.';

function renderRawResults(data, rangeLabel) {
    const sorted = data.slice().sort((a, b) => String(b.sale.date).localeCompare(String(a.sale.date)));
    showReportTable(
        [
            { label: 'Date', type: 'text' },
            { label: 'Sale', type: 'text' },
            { label: 'Customer', type: 'text' },
            { label: 'Product', type: 'text' },
            { label: 'Qty', type: 'num', total: true },
            { label: 'Unit price', type: 'money' },
            { label: 'Line total', type: 'money', total: true }
        ],
        sorted.map(item => [
            formatSaleDate(item.sale.date),
            item.sale.saleCode,
            item.sale.customer?.name || 'Walk-in',
            item.product.name,
            item.quantity,
            item.unitPrice,
            item.subtotal
        ]),
        rangeLabel, { note: LINE_TOTAL_NOTE, filename: 'sales-items' });
}

function renderGroupedByProduct(data, rangeLabel) {
    const grouped = {};
    data.forEach(item => {
        const key = item.product.name;
        if (!grouped[key]) grouped[key] = { qty: 0, revenue: 0 };
        grouped[key].qty += item.quantity;
        grouped[key].revenue += Number(item.subtotal);
    });
    const rows = Object.entries(grouped)
        .sort((a, b) => b[1].revenue - a[1].revenue)
        .map(([name, v]) => [name, v.qty, v.revenue]);
    showReportTable(
        [
            { label: 'Product', type: 'text' },
            { label: 'Qty sold', type: 'num', total: true },
            { label: 'Sales', type: 'money', total: true }
        ],
        rows, rangeLabel, { note: LINE_TOTAL_NOTE, filename: 'by-product' });
}

function renderGroupedByCustomer(data, rangeLabel) {
    const grouped = {};
    data.forEach(item => {
        const key = item.sale.customer?.name || 'Walk-in';
        if (!grouped[key]) grouped[key] = { revenue: 0, sales: new Set() };
        grouped[key].revenue += Number(item.subtotal);
        grouped[key].sales.add(item.sale.id);
    });
    const rows = Object.entries(grouped)
        .sort((a, b) => b[1].revenue - a[1].revenue)
        .map(([name, v]) => [name, v.sales.size, v.revenue]);
    showReportTable(
        [
            { label: 'Customer', type: 'text' },
            { label: 'Sales', type: 'num' },
            { label: 'Total spent', type: 'money', total: true }
        ],
        rows, rangeLabel, { note: LINE_TOTAL_NOTE, filename: 'by-customer' });
}

function renderProfitReport(data, summary, rangeLabel) {
    const banner = summary.profitIsIncomplete
        ? `<div class="banner banner-warning">${summary.costPendingUnits} unit${summary.costPendingUnits === 1 ? ' was' : 's were'} sold before the purchase was entered, so their cost is not known yet. Profit is overstated until the purchase is recorded.</div>`
        : '';
    const rows = data
        .slice().sort((a, b) => Number(b.profit) - Number(a.profit))
        .map(r => {
            const revenue = Number(r.revenue);
            const margin = revenue > 0 ? Math.round(Number(r.profit) * 1000 / revenue) / 10 : 0;
            return [r.productName, Number(r.quantitySold), revenue, Number(r.cost), Number(r.profit), margin + '%'];
        });
    showReportTable(
        [
            { label: 'Product', type: 'text' },
            { label: 'Qty sold', type: 'num', total: true },
            { label: 'Revenue', type: 'money', total: true },
            { label: 'Cost', type: 'money', total: true },
            { label: 'Profit', type: 'money', total: true },
            { label: 'Margin', type: 'num' }
        ],
        rows, rangeLabel,
        { banner, note: 'This view uses the date range only. The other filters do not apply.', filename: 'profit-by-product' });
}

function downloadReportCsv() {
    if (!currentReportExport) return;
    const quote = value => {
        const text = String(value ?? '');
        return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
    };
    const lines = [currentReportExport.columns.map(c => quote(c.label)).join(',')]
        .concat(currentReportExport.rows.map(r => r.map(quote).join(',')));
    const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = currentReportExport.filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(link.href);
}