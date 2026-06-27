function renderProducts() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Products</h1>
            <button onclick="showAddProduct()">+ Add product</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Category</th>
                    <th>Name</th>
                    <th>Code</th>
                    <th>Unit</th>
                    <th>Sell Price</th>
                    <th>Retail Price</th>
                    <th>Wholesale Price</th>
                    <th>Stock</th>
                    <th>Low Stock Threshold</th>
                    <th>Available</th>
                    <th>Created At</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="products-tbody">
                <tr><td colspan="13">Loading...</td></tr>
            </tbody>
        </table>    
    `;

    loadProducts();
}

async function loadProducts() {
    const products = await apiGet('/api/products');
    const tbody = document.getElementById('products-tbody');

    if (products.length === 0) {
        tbody.innerHTML = `<tr><td colspan="13">No products Found</td></tr>`;
        return;
    }

    tbody.innerHTML = products.map(prod => `
        <tr>
            <td>${prod.id}</td>
            <td>${prod.category?.name}</td>
            <td>${prod.name}</td>
            <td>${prod.code}</td>
            <td>${prod.unit}</td>
            <td>${prod.sellPrice}</td>
            <td>${prod.priceRetail}</td>
            <td>${prod.priceWholesale}</td>
            <td>${prod.stock}</td>
            <td>${prod.lowStockThreshold}</td>
            <td>${prod.available}</td>
            <td>${prod.createdAt}</td>
            <td>
                <button onclick="editProduct(${prod.id}, '${prod.category?.id}', '${prod.name}', '${prod.code}',
                                '${prod.unit}', '${prod.sellPrice}', '${prod.priceRetail}', '${prod.priceWholesale}',
                                '${prod.stock}', '${prod.lowStockThreshold}', '${prod.available}')">Edit</button>
                <button onclick="deleteProduct(${prod.id})">Delete</button>
            </td>
        </tr>
    `).join('');
}

async function deleteProduct(id) {
    console.log('Deleting:', `/api/products/${id}`);
    if (confirm('Are you sure you want to delete this product?')) {
        await apiDelete(`/api/products/${id}`);
        loadProducts();
    }
}

function showAddProduct() {
    const category = prompt('product category:');
    const name = prompt('product name:');
    const unit = prompt('product unit:');
    const sellPrice = prompt('product sell price:');
    const priceRetail = prompt('product retail price:');
    const priceWholesale = prompt('product wholesale price:');
    const stock = prompt('product stock:');
    const lowStockThreshold = prompt('product low stock threshold:');
    const available = prompt('Available? (true/false):', 'true');
    if (category) addProduct(category, name, unit, sellPrice, priceRetail, priceWholesale, stock, lowStockThreshold, available);
}

async function addProduct(category, name, unit, sellPrice, priceRetail, priceWholesale, stock, lowStockThreshold, available) {
    await apiPost('/api/products', { category: { id: parseInt(category) },
    name, unit, sellPrice, priceRetail, priceWholesale, stock, lowStockThreshold, available
    });
    loadProducts();
}

async function editProduct(id, currentCategory, currentName, currentUnit, currentSellPrice, currentPriceRetail,
                            currentPriceWholesale, currentStock, currentLowStockThreshold, currentAvailable) {
    const category = prompt('New category:', currentCategory);
    const name = prompt('New name:', currentName);
    const unit = prompt('New unit:', currentUnit);
    const sellPrice = prompt('New sell price:', currentSellPrice);
    const priceRetail = prompt('New retail price:', currentPriceRetail);
    const priceWholesale = prompt('New wholesale price:', currentPriceWholesale);
    const stock = prompt('New stock:', currentStock);
    const lowStockThreshold = prompt('New low stock threshold:', currentLowStockThreshold);
    const available = prompt('Available? (true/false):', currentAvailable);
    if (category) {
        await apiPut(`/api/products/${id}`, { category: { id: parseInt(category) },
        name, unit, sellPrice, priceRetail, priceWholesale, stock, lowStockThreshold, available
        });
        loadProducts();
    }
}