let customersCache = new Map();

function renderCustomers() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Customers</h1>
            <span class="spacer"></span>
            <button onclick="showCustomerForm()">+ Add customer</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Name</th>
                    <th>Phone</th>
                    <th>Address</th>
                    <th class="num">Discount</th>
                    <th>Price tier</th>
                    <th>Added</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="customers-tbody">
                <tr><td colspan="7">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadCustomers();
}

async function loadCustomers() {
    try {
        const customers = await apiGet('/api/customers');
        const tbody = document.getElementById('customers-tbody');
        customersCache = new Map(customers.map(c => [c.id, c]));

        if (customers.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7">No customers found</td></tr>`;
            return;
        }

        tbody.innerHTML = customers.map(cust => `
            <tr>
                <td>${escapeHtml(cust.name)}</td>
                <td>${escapeHtml(cust.phone ?? '')}</td>
                <td>${escapeHtml(cust.address ?? '')}</td>
                <td class="num">${formatDiscount(cust.discountPercentage)}%</td>
                <td><span class="chip ${cust.priceTier === 'WHOLESALE' ? 'chip-info' : ''}">${escapeHtml(cust.priceTier)}</span></td>
                <td>${escapeHtml((cust.createdAt || '').slice(0, 10))}</td>
                <td>
                    <button class="btn-small btn-secondary" onclick="showCustomerForm(${cust.id})">Edit</button>
                    <button class="btn-small btn-danger" onclick="deleteCustomer(${cust.id})">Delete</button>
                </td>
            </tr>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

async function deleteCustomer(id) {
    const cust = customersCache.get(id);
    const ok = await confirmDialog({
        title: 'Delete customer',
        message: `Delete "${cust ? cust.name : 'this customer'}"?`,
        confirmText: 'Delete',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/customers/${id}`);
        toast('Customer deleted');
        loadCustomers();
    } catch (error) {
        showError(error);
    }
}

async function showCustomerForm(id) {
    const existing = id ? customersCache.get(id) : null;

    const values = await formDialog({
        title: existing ? 'Edit customer' : 'Add customer',
        submitText: existing ? 'Save changes' : 'Add customer',
        fields: [
            { name: 'name', label: 'Name', type: 'text', required: true, value: existing?.name },
            { name: 'phone', label: 'Phone', type: 'text', value: existing?.phone },
            { name: 'address', label: 'Address', type: 'text', value: existing?.address },
            { name: 'discountPercentage', label: 'Discount (%)', type: 'number', step: '0.01', min: 0, value: existing?.discountPercentage ?? 0 },
            {
                name: 'priceTier', label: 'Price tier', type: 'select',
                value: existing?.priceTier ?? 'RETAIL',
                options: [{ value: 'RETAIL', label: 'Retail' }, { value: 'WHOLESALE', label: 'Wholesale' }]
            }
        ]
    });
    if (!values) return;

    try {
        if (existing) {
            await apiPut(`/api/customers/${id}`, values);
            toast('Customer updated');
        } else {
            await apiPost('/api/customers', values);
            toast('Customer added');
        }
        loadCustomers();
    } catch (error) {
        showError(error);
    }
}
