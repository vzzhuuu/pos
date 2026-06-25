function renderPurchases() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>purchases</h1>
            <button onclick="showAddPurchase()">+ Add purchase</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Supplier</th>
                    <th>User</th>
                    <th>Total Amount</th>
                    <th>Date</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="purchases-tbody">
                <tr><td colspan="6">Loading...</td></tr>
            </tbody>
        </table>    
    `;

    loadPurchases();
}

async function loadPurchases() {
    const purchases = await apiGet('/api/purchases');
    const tbody = document.getElementById('purchases-tbody');

    if (purchases.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6">No purchases Found</td></tr>`;
        return;
    }

    tbody.innerHTML = purchases.map(prod => `
        <tr>
            <td>${prod.id}</td>
            <td>${prod.supplier?.name}</td>
            <td>${prod.user?.username}</td>
            <td>${prod.totalAmount}</td>
            <td>${prod.date}</td>
            <td>
                <button onclick="editPurchase(${prod.id}, '${prod.supplier?.id}', '${prod.user?.id}',
                                '${prod.totalAmount}', '${prod.date}')">Edit</button>
                <button onclick="deletePurchase(${prod.id})">Delete</button>
            </td>
        </tr>
    `).join('');
}

async function deletePurchase(id) {
    console.log('Deleting:', `/api/purchases/${id}`);
    if (confirm('Are you sure you want to delete this purchase?')) {
        await apiDelete(`/api/purchases/${id}`);
        loadPurchases();
    }
}

function showAddPurchase() {
    const supplier = prompt('purchase supplier:');
    const user = prompt('purchase user:');
    const totalAmount = prompt('purchase total amount:');
    const date = prompt('purchase date:');
    if (supplier) addPurchase(supplier, user, totalAmount, date);
}

async function addPurchase(supplier, user, totalAmount, date) {
    await apiPost('/api/purchases', { supplier: { id: parseInt(supplier) },
    user: { id: parseInt(user) }, totalAmount, date
    });
    loadPurchases();
}

async function editPurchase(id, currentSupplier, currentUser, currentTotalAmount, currentDate) {
    const supplier = prompt('New supplier:', currentSupplier);
    const user = prompt('New user:', currentUser);
    const totalAmount = prompt('New total amount:', currentTotalAmount);
    const date = prompt('New date:', currentDate);
    if (supplier) {
        await apiPut(`/api/purchases/${id}`, { supplier: { id: parseInt(supplier) },
        user: { id: parseInt(user) }, totalAmount, date
        });
        loadPurchases();
    }
}