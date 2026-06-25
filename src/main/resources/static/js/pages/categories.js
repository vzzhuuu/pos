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
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody id="categories-tbody">
                <tr><td colspan="3">Loading...</td></tr>
            </tbody>
        </table>
    `;

    loadCategories();
}

async function loadCategories() {
    const categories = await apiGet('/api/categories');
    const tbody = document.getElementById('categories-tbody');

    if (categories.length === 0) {
        tbody.innerHTML = `<tr><td colspan="3">No Categories Found</td></tr>`;
        return;
    }

    tbody.innerHTML = categories.map(cat => `
        <tr>
            <td>${cat.id}</td>
            <td>${cat.name}</td>
            <td>
                <button onclick="editCategory(${cat.id}, '${cat.name}')">Edit</button>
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
    if (name) addCategory(name);
}

async function addCategory(name) {
    await apiPost('/api/categories', { name });
    loadCategories();
}

async function editCategory(id, currentName) {
    const name = prompt('New name:', currentName);
    if (name) {
        await apiPut(`/api/categories/${id}`, { name });
        loadCategories();
    }
}
