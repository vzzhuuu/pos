let currentProductsPage = 0;
const productsPageSize = 4;
let productsSearchTimeout;

function renderProducts() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Products</h1>
            <button onclick="showAddProduct()">+ Add product</button>
        </div>
        <input type="text" id="products-search" placeholder="Search by name or code..." oninput="onProductsSearch()"/>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Category</th>
                    <th>Name</th>
                    <th>Code</th>
                    <th>Unit</th>
                    <th>Retail Price</th>
                    <th>Wholesale Price</th>
                    <th>Stock</th>
                    <th>Low Stock Threshold</th>
                    <th>Available</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="products-tbody">
                <tr><td colspan="11">Loading...</td></tr>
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

async function loadProducts() {
    const search = document.getElementById('products-search').value;
    const data = await apiGet(`/api/products/paginated?search=${encodeURIComponent(search)}&page=${currentProductsPage}&size=${productsPageSize}`);
    const tbody = document.getElementById('products-tbody');

    if (data.content.length === 0) {
        tbody.innerHTML = `<tr><td colspan="11">No products Found</td></tr>`;
    } else {
        tbody.innerHTML = data.content.map(prod => `
            <tr>
                <td>${prod.id}</td>
                <td>${prod.category?.name}</td>
                <td>${prod.name}</td>
                <td>${prod.code}</td>
                <td>${prod.unit}</td>
                <td>${prod.priceRetail}</td>
                <td>${prod.priceWholesale}</td>
                <td>${prod.stock}</td>
                <td>${prod.lowStockThreshold}</td>
                <td>${prod.available}</td>
                <td>
                    <button onclick="manageUnits(${prod.id}, '${prod.name}')">Units</button>
                    <button onclick="editProduct(${prod.id}, '${prod.category?.id}', '${prod.name}', '${prod.code}',
                                    '${prod.unit}', '${prod.priceRetail}', '${prod.priceWholesale}',
                                    '${prod.stock}', '${prod.lowStockThreshold}', '${prod.available}')">Edit</button>
                    <button class="btn-danger" onclick="deleteProduct(${prod.id})">Delete</button>
                </td>
            </tr>
        `).join('');
    }

    document.getElementById('products-page-info').textContent =
        `Page ${data.number + 1} of ${data.totalPages} (${data.totalElements} total)`;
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
    if (confirm('Are you sure you want to delete this product?')) {
        try {
            await apiDelete(`/api/products/${id}`);
            loadProducts();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}

function showAddProduct() {
    const category = prompt('product category:');
    const name = prompt('product name:');
    const unit = prompt('product unit:');
    const priceRetail = prompt('product retail price:');
    const priceWholesale = prompt('product wholesale price:');
    const stock = prompt('product stock:');
    const lowStockThreshold = prompt('product low stock threshold:');
    const available = prompt('Available? (true/false):', 'true');
    if (category) addProduct(category, name, unit, priceRetail, priceWholesale, stock, lowStockThreshold, available);
}

async function addProduct(category, name, unit, priceRetail, priceWholesale, stock, lowStockThreshold, available) {
    try {
        await apiPost('/api/products', { category: { id: parseInt(category) },
            name, unit, priceRetail, priceWholesale, stock, lowStockThreshold, available
        });
        loadProducts();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function editProduct(id, currentCategory, currentName, currentUnit, currentPriceRetail,
                            currentPriceWholesale, currentStock, currentLowStockThreshold, currentAvailable) {
    const category = prompt('New category:', currentCategory);
    const name = prompt('New name:', currentName);
    const unit = prompt('New unit:', currentUnit);
    const priceRetail = prompt('New retail price:', currentPriceRetail);
    const priceWholesale = prompt('New wholesale price:', currentPriceWholesale);
    const stock = prompt('New stock:', currentStock);
    const lowStockThreshold = prompt('New low stock threshold:', currentLowStockThreshold);
    const available = prompt('Available? (true/false):', currentAvailable);
    if (category) {
        try {
            await apiPut(`/api/products/${id}`, { category: { id: parseInt(category) },
                name, unit, priceRetail, priceWholesale, stock, lowStockThreshold, available
            });
            loadProducts();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}

async function manageUnits(productId, productName) {
    document.getElementById('main-content').innerHTML = `
        <div>
            <button onclick="renderProducts()">← Back to Products</button>
            <h1>Units for ${productName}</h1>
            <button onclick="showAddUnit(${productId})">+ Add Unit</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Unit Name</th>
                    <th>Conversion Factor</th>
                    <th>Override Price</th>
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
    const units = await apiGet(`/api/product_units/product/${productId}`);
    const tbody = document.getElementById('units-tbody');

    if (units.length === 0) {
        tbody.innerHTML = `<tr><td colspan="4">No units found</td></tr>`;
        return;
    }

    tbody.innerHTML = units.map(u => `
        <tr>
            <td>${u.unitName}</td>
            <td>${u.conversionFactor}</td>
            <td>${u.overridePrice ?? 'Auto-calculated'}</td>
            <td>
                <button onclick="editUnit(${u.id}, '${u.unitName}', ${u.conversionFactor}, ${u.overridePrice}, ${productId})">Edit</button>
                <button onclick="deleteUnit(${u.id}, ${productId})">Delete</button>
            </td>
        </tr>
    `).join('');
}

function showAddUnit(productId) {
    const unitName = prompt('Unit name (e.g. pack, carton):');
    const conversionFactor = prompt('Conversion factor (how many base units, e.g. 6):');
    const overridePrice = prompt('Override price (leave blank to auto-calculate):');
    if (unitName) addUnit(productId, unitName, conversionFactor, overridePrice);
}

async function addUnit(productId, unitName, conversionFactor, overridePrice) {
    try {
        await apiPost('/api/product_units', {
            product: { id: productId },
            unitName,
            conversionFactor: parseInt(conversionFactor),
            overridePrice: overridePrice ? parseFloat(overridePrice) : null
        });
        loadUnits(productId);
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function editUnit(id, currentName, currentFactor, currentPrice, productId) {
    const unitName = prompt('New unit name:', currentName);
    const conversionFactor = prompt('New conversion factor:', currentFactor);
    const overridePrice = prompt('New override price (leave blank for auto):', currentPrice === 'null' ? '' : currentPrice);
    if (unitName) {
        try {
            await apiPut(`/api/product_units/${id}`, {
                product: { id: productId },
                unitName,
                conversionFactor: parseInt(conversionFactor),
                overridePrice: overridePrice ? parseFloat(overridePrice) : null
            });
            loadUnits(productId);
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}

async function deleteUnit(id, productId) {
    if (confirm('Delete this unit?')) {
        try {
            await apiDelete(`/api/product_units/${id}`);
            loadUnits(productId);
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}
