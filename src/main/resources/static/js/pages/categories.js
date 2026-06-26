function renderCategories() {
    document.getElementById('main-content').innerHTML = `
        <div>
            <h1>Categories</h1>
            <button onclick="showAddCategory()">+ Add Category</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>ID</th>
                    <th>Name</th>
                    <th>Prefix</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="categories-tbody">
                <tr><td colspan="4">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadCategories();
}

async function loadCategories() {
    const categories = await apiGet('/api/categories');
    const tbody = document.getElementById('categories-tbody');

    if (categories.length === 0) {
        tbody.innerHTML = `<tr><td colspan="4">No Categories Found</td></tr>`;
        return;
    }

    tbody.innerHTML = categories.map(cat => `
        <tr>
            <td>${cat.id}</td>
            <td>${cat.name}</td>
            <td>${cat.prefix}</td>
            <td>
                <button onclick="editCategory(${cat.id}, '${cat.name}', '${cat.prefix}')">Edit</button>
                <button onclick="deleteCategory(${cat.id})">Delete</button>
            </td>
        </tr>
    `).join('');
}

async function deleteCategory(id) {
    console.log('Deleting:', `/api/categories/${id}`);
    if (confirm('Are you sure you want to delete this category?')) {
        await apiDelete(`/api/categories/${id}`);
        loadCategories();
    }
}

function showAddCategory() {
    const name = prompt('Category name:');
    const prefix = prompt('Category prefix (e.g. ANT):');
    if (name) addCategory(name, prefix);
}

async function addCategory(name, prefix) {
    await apiPost('/api/categories', { name, prefix });
    loadCategories();
}

async function editCategory(id, currentName, currentPrefix) {
    const name = prompt('New name:', currentName);
    const prefix = prompt('New prefix:', currentPrefix);
    if (name) {
        await apiPut(`/api/categories/${id}`, { name, prefix });
        loadCategories();
    }
}
