function renderCustomers() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Customers</h1>
            <button onclick="showAddCustomer()">+ Add Customer</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Name</th>
                    <th>Phone</th>
                    <th>Address</th>
                    <th>Discount(%)</th>
                    <th>Price Tier</th>
                    <th>Created At</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="customers-tbody">
                <tr><td colspan="8">Loading...</td></tr>
            </tbody>
        </table>
    `;
    
    loadCustomers();
}

async function loadCustomers() {
    const customers = await apiGet('/api/customers');
    const tbody = document.getElementById('customers-tbody');

    if (customers.length === 0) {
        tbody.innerHTML = `<tr><td colspan="8">No customers Found</td></tr>`;
        return;
    }

    tbody.innerHTML = customers.map(cust => `
        <tr>
            <td>${cust.id}</td>
            <td>${cust.name}</td>
            <td>${cust.phone}</td>
            <td>${cust.address}</td>
            <td>${cust.discountPercentage}</td>
            <td>${cust.priceTier}</td>
            <td>${cust.createdAt}</td>
            <td>
                <button onclick="editCustomer(${cust.id}, '${cust.name}', '${cust.phone}', '${cust.address}', '${cust.discountPercentage}', '${cust.priceTier}')">Edit</button>
                <button onclick="deleteCustomer(${cust.id})">Delete</button>
            </td>
        </tr>
    `).join('');
}

async function deleteCustomer(id) {
    if (confirm('Are you sure you want to delete this customer?')) {
        try {
            await apiDelete(`/api/customers/${id}`);
            loadCustomers();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}

function showAddCustomer() {
    const name = prompt('Customer name:');
    const phone = prompt('Customer phone:');
    const address = prompt('Customer address:');
    const discountPercentage = prompt('customer discount percentage:');
    const priceTier = prompt('Customer price tier:');
    if (name) addCustomer(name, phone, address, discountPercentage, priceTier);
}

async function addCustomer(name, phone, address, discountPercentage, priceTier) {
    try {
        await apiPost('/api/customers', { name, phone, address, discountPercentage, priceTier });
        loadCustomers();
    } catch (error) {
        alert('Error: ' + error.message);
    }
}

async function editCustomer(id, currentName, currentPhone, currentAddress, currentDiscount, currentPriceTier) {
    const name = prompt('New name:', currentName);
    const phone = prompt('New phone:', currentPhone);
    const address = prompt('New address:', currentAddress);
    const discountPercentage = prompt('New discount:', currentDiscount);
    const priceTier = prompt('New price tier:', currentPriceTier);
    if (name) {
        try {
            await apiPut(`/api/customers/${id}`, { name, phone, address, discountPercentage, priceTier });
            loadCustomers();
        } catch (error) {
            alert('Error: ' + error.message);
        }
    }
}