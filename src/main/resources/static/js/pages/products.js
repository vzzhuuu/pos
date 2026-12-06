let currentProductsPage = 0;
const productsPageSize = 12;
let productsSearchTimeout;
let productsCache = new Map();   // id -> product, so buttons only need the id (names with ' or " are safe)
let unitsCache = new Map();      // id -> unit

function renderProducts() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Products</h1>
            <span class="spacer"></span>
            <input type="text" id="products-search" placeholder="Search by name or code..."
                   oninput="onProductsSearch()" style="max-width: 320px; margin: 0;"/>
            <button onclick="showProductForm()">+ Add product</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Code</th>
                    <th>Name</th>
                    <th>Category</th>
                    <th>Unit</th>
                    <th class="num">Retail</th>
                    <th class="num">Wholesale</th>
                    <th class="num">Stock</th>
                    <th>Status</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="products-tbody">
                <tr><td colspan="9">Loading...</td></tr>
            </tbody>
        </table>
        <div id="products-pagination">
            <button class="btn-secondary" onclick="changeProductsPage(-1)">Previous</button>
            <span id="products-page-info"></span>
            <button class="btn-secondary" onclick="changeProductsPage(1)">Next</button>
        </div>
    `;

    currentProductsPage = 0;
    loadProducts();
}

function productStatusChip(prod) {
    if (!prod.available) return '<span class="chip chip-danger">Unavailable</span>';
    if (prod.stock <= prod.lowStockThreshold) return '<span class="chip chip-warning">Low stock</span>';
    return '<span class="chip chip-success">In stock</span>';
}

async function loadProducts() {
    try {
        const search = document.getElementById('products-search').value;
        const data = await apiGet(`/api/products/paginated?search=${encodeURIComponent(search)}&page=${currentProductsPage}&size=${productsPageSize}`);
        const tbody = document.getElementById('products-tbody');

        productsCache = new Map(data.content.map(p => [p.id, p]));

        if (data.content.length === 0) {
            tbody.innerHTML = `<tr><td colspan="9">No products found</td></tr>`;
        } else {
            tbody.innerHTML = data.content.map(prod => `
                <tr>
                    <td>${escapeHtml(prod.code)}</td>
                    <td>${escapeHtml(prod.name)}</td>
                    <td>${escapeHtml(prod.category?.name ?? '')}</td>
                    <td>${escapeHtml(prod.unit)}</td>
                    <td class="num">${formatMoney(prod.priceRetail)}</td>
                    <td class="num">${formatMoney(prod.priceWholesale)}</td>
                    <td class="num">${prod.stock}</td>
                    <td>${productStatusChip(prod)}</td>
                    <td>
                        ${can('ADJUST_STOCK') ? `<button class="btn-small" onclick="manageStock(${prod.id})">Stock</button>` : ''}
                        <button class="btn-small" onclick="manageUnits(${prod.id})">Units</button>
                        <button class="btn-small btn-secondary" onclick="showProductForm(${prod.id})">Edit</button>
                        <button class="btn-small btn-danger" onclick="deleteProduct(${prod.id})">Delete</button>
                    </td>
                </tr>
            `).join('');
        }

        document.getElementById('products-page-info').textContent =
            `Page ${data.number + 1} of ${Math.max(data.totalPages, 1)} (${data.totalElements} total)`;
    } catch (error) {
        showError(error);
    }
}

function onProductsSearch() {
    clearTimeout(productsSearchTimeout);
    productsSearchTimeout = setTimeout(() => {
        currentProductsPage = 0;
        loadProducts();
    }, 300);
}

function changeProductsPage(direction) {
    currentProductsPage += direction;
    if (currentProductsPage < 0) currentProductsPage = 0;
    loadProducts();
}

async function deleteProduct(id) {
    const prod = productsCache.get(id);
    const ok = await confirmDialog({
        title: 'Delete product',
        message: `Delete "${prod ? prod.name : 'this product'}"? This cannot be undone.`,
        confirmText: 'Delete',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/products/${id}`);
        toast('Product deleted');
        loadProducts();
    } catch (error) {
        showError(error);
    }
}

// One form for both adding (no id) and editing (id of an existing product).
// Stock is not here on purpose: it only changes through purchases, sales and stock adjustments.
async function showProductForm(id) {
    const existing = id ? productsCache.get(id) : null;

    let categories;
    try {
        categories = await apiGet('/api/categories');
    } catch (error) {
        showError(error);
        return;
    }
    if (categories.length === 0) {
        toast('Add a category first (Inventory > Categories)', 'warning');
        return;
    }

    const values = await formDialog({
        title: existing ? 'Edit product' : 'Add product',
        submitText: existing ? 'Save changes' : 'Add product',
        fields: [
            { name: 'name', label: 'Name', type: 'text', required: true, value: existing?.name },
            {
                name: 'categoryId', label: 'Category', type: 'select', required: true,
                value: existing?.category?.id,
                options: categories.map(c => ({ value: c.id, label: c.name }))
            },
            { name: 'unit', label: 'Base unit (e.g. tablet, box)', type: 'text', required: true, value: existing?.unit },
            { name: 'priceRetail', label: 'Retail price', type: 'number', step: '0.01', min: 0, required: true, value: existing?.priceRetail },
            { name: 'priceWholesale', label: 'Wholesale price', type: 'number', step: '0.01', min: 0, required: true, value: existing?.priceWholesale },
            { name: 'lowStockThreshold', label: 'Low stock threshold', type: 'number', min: 0, required: true, value: existing?.lowStockThreshold ?? 0 },
            { name: 'leadTime', label: 'Lead time (days, optional)', type: 'number', min: 0, value: existing?.leadTime },
            {
                name: 'available', label: 'Available for sale', type: 'select',
                value: existing ? String(existing.available) : 'true',
                options: [{ value: 'true', label: 'Yes' }, { value: 'false', label: 'No' }]
            }
        ]
    });
    if (!values) return;

    const body = {
        category: { id: parseInt(values.categoryId) },
        name: values.name,
        unit: values.unit,
        priceRetail: values.priceRetail,
        priceWholesale: values.priceWholesale,
        lowStockThreshold: values.lowStockThreshold,
        available: values.available === 'true'
    };
    if (values.leadTime !== null) body.leadTime = values.leadTime;

    try {
        if (existing) {
            await apiPut(`/api/products/${id}`, body);
            toast('Product updated');
        } else {
            await apiPost('/api/products', body);
            toast('Product added');
        }
        loadProducts();
    } catch (error) {
        showError(error);
    }
}

// ---------- Units ----------

async function manageUnits(productId) {
    const product = productsCache.get(productId);
    const productName = product ? product.name : 'product';

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <button class="btn-secondary" onclick="renderProducts()">← Back to products</button>
            <h1>Units for ${escapeHtml(productName)}</h1>
            <span class="spacer"></span>
            <button onclick="showUnitForm(${productId})">+ Add unit</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Unit name</th>
                    <th class="num">Conversion factor</th>
                    <th class="num">Override price</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="units-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadUnits(productId);
}

async function loadUnits(productId) {
    try {
        const units = await apiGet(`/api/product_units/product/${productId}`);
        const tbody = document.getElementById('units-tbody');
        unitsCache = new Map(units.map(u => [u.id, u]));

        if (units.length === 0) {
            tbody.innerHTML = `<tr><td colspan="4">No units found</td></tr>`;
            return;
        }

        tbody.innerHTML = units.map(u => `
            <tr>
                <td>${escapeHtml(u.unitName)}</td>
                <td class="num">${u.conversionFactor}</td>
                <td class="num">${u.overridePrice == null ? 'Auto-calculated' : formatMoney(u.overridePrice)}</td>
                <td>
                    <button class="btn-small btn-secondary" onclick="showUnitForm(${productId}, ${u.id})">Edit</button>
                    <button class="btn-small btn-danger" onclick="deleteUnit(${u.id}, ${productId})">Delete</button>
                </td>
            </tr>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

async function showUnitForm(productId, unitId) {
    const existing = unitId ? unitsCache.get(unitId) : null;

    const values = await formDialog({
        title: existing ? 'Edit unit' : 'Add unit',
        submitText: existing ? 'Save changes' : 'Add unit',
        fields: [
            { name: 'unitName', label: 'Unit name (e.g. pack, carton)', type: 'text', required: true, value: existing?.unitName },
            { name: 'conversionFactor', label: 'Base units in one of these (e.g. 6)', type: 'number', min: 1, required: true, value: existing?.conversionFactor },
            { name: 'overridePrice', label: 'Override price (leave blank to auto-calculate)', type: 'number', step: '0.01', min: 0, value: existing?.overridePrice }
        ]
    });
    if (!values) return;

    const body = {
        product: { id: productId },
        unitName: values.unitName,
        conversionFactor: Math.round(values.conversionFactor),
        overridePrice: values.overridePrice
    };

    try {
        if (existing) {
            await apiPut(`/api/product_units/${unitId}`, body);
            toast('Unit updated');
        } else {
            await apiPost('/api/product_units', body);
            toast('Unit added');
        }
        loadUnits(productId);
    } catch (error) {
        showError(error);
    }
}

async function deleteUnit(id, productId) {
    const unit = unitsCache.get(id);
    const ok = await confirmDialog({
        title: 'Delete unit',
        message: `Delete the "${unit ? unit.unitName : 'this'}" unit?`,
        confirmText: 'Delete',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/product_units/${id}`);
        toast('Unit deleted');
        loadUnits(productId);
    } catch (error) {
        showError(error);
    }
}