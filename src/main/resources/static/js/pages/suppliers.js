let suppliersCache = new Map();

function renderSuppliers() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Suppliers</h1>
            <span class="spacer"></span>
            <button onclick="showSupplierForm()">+ Add supplier</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Name</th>
                    <th>Phone</th>
                    <th>Address</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="suppliers-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadSuppliers();
}

async function loadSuppliers() {
    try {
        const suppliers = await apiGet('/api/suppliers');
        const tbody = document.getElementById('suppliers-tbody');
        suppliersCache = new Map(suppliers.map(s => [s.id, s]));

        if (suppliers.length === 0) {
            tbody.innerHTML = `<tr><td colspan="4">No suppliers found</td></tr>`;
            return;
        }

        tbody.innerHTML = suppliers.map(sup => `
            <tr>
                <td>${escapeHtml(sup.name)}</td>
                <td>${escapeHtml(sup.phone ?? '')}</td>
                <td>${escapeHtml(sup.address ?? '')}</td>
                <td>
                    <button class="btn-small btn-secondary" onclick="showSupplierForm(${sup.id})">Edit</button>
                    <button class="btn-small btn-danger" onclick="deleteSupplier(${sup.id})">Delete</button>
                </td>
            </tr>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

async function deleteSupplier(id) {
    const sup = suppliersCache.get(id);
    const ok = await confirmDialog({
        title: 'Delete supplier',
        message: `Delete "${sup ? sup.name : 'this supplier'}"?`,
        confirmText: 'Delete',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/suppliers/${id}`);
        toast('Supplier deleted');
        loadSuppliers();
    } catch (error) {
        showError(error);
    }
}

async function showSupplierForm(id) {
    const existing = id ? suppliersCache.get(id) : null;

    const values = await formDialog({
        title: existing ? 'Edit supplier' : 'Add supplier',
        submitText: existing ? 'Save changes' : 'Add supplier',
        fields: [
            { name: 'name', label: 'Name', type: 'text', required: true, value: existing?.name },
            { name: 'phone', label: 'Phone', type: 'text', value: existing?.phone },
            { name: 'address', label: 'Address', type: 'text', value: existing?.address }
        ]
    });
    if (!values) return;

    try {
        if (existing) {
            await apiPut(`/api/suppliers/${id}`, values);
            toast('Supplier updated');
        } else {
            await apiPost('/api/suppliers', values);
            toast('Supplier added');
        }
        loadSuppliers();
    } catch (error) {
        showError(error);
    }
}
