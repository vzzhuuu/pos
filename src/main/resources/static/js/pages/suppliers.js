function renderSuppliers() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Suppliers</h1>
            <button onclick="showAddSupplier()">+ Add Supplier</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Name</th>
                    <th>Phone</th>
                    <th>Address</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="suppliers-tbody">
                <tr><td colspan="5">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadSuppliers();
}

async function loadSuppliers() {
    const Suppliers = await apiGet('/api/suppliers');
    const tbody = document.getElementById('suppliers-tbody');

    if (Suppliers.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5">No Suppliers Found</td></tr>`;
        return;
    }

    tbody.innerHTML = Suppliers.map(sup => `
        <tr>
            <td>${sup.id}</td>
            <td>${sup.name}</td>
            <td>${sup.phone}</td>
            <td>${sup.address}</td>
            <td>
                <button onclick="editSupplier(${sup.id}, '${sup.name}', '${sup.phone}', '${sup.address}')">Edit</button>
                <button onclick="deleteSupplier(${sup.id})">Delete</button>
            </td>
        </tr>
    `).join('');
}

async function deleteSupplier(id) {
    if (confirm('Are you sure you want to delete this supplier?')) {
        try {
            await apiDelete(`/api/suppliers/${id}`);
            loadSuppliers();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}

function showAddSupplier() {
    const name = prompt('Supplier name:');
    const phone = prompt('Supplier phone:');
    const address = prompt('Supplier address:');
    if (name) addSupplier(name, phone, address);
}

async function addSupplier(name, phone, address) {
    try {
        await apiPost('/api/suppliers', { name, phone, address });
        loadSuppliers();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function editSupplier(id, currentName, currentPhone, currentAddress) {
    const name = prompt('New supplier name:', currentName);
    const phone = prompt('New phone:', currentPhone);
    const address = prompt('New address:', currentAddress);
    if (name) {
        try {
            await apiPut(`/api/suppliers/${id}`, { name, phone, address });
            loadSuppliers();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}