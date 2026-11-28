let categoriesCache = new Map();

function renderCategories() {
    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Categories</h1>
            <span class="spacer"></span>
            <button onclick="showCategoryForm()">+ Add category</button>
        </div>
        <table class="data-table">
            <thead>
                <tr>
                    <th>Name</th>
                    <th>Code prefix</th>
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
    try {
        const categories = await apiGet('/api/categories');
        const tbody = document.getElementById('categories-tbody');
        categoriesCache = new Map(categories.map(c => [c.id, c]));

        if (categories.length === 0) {
            tbody.innerHTML = `<tr><td colspan="3">No categories found</td></tr>`;
            return;
        }

        tbody.innerHTML = categories.map(cat => `
            <tr>
                <td>${escapeHtml(cat.name)}</td>
                <td><span class="chip chip-info">${escapeHtml(cat.prefix)}</span></td>
                <td>
                    <button class="btn-small btn-secondary" onclick="showCategoryForm(${cat.id})">Edit</button>
                    <button class="btn-small btn-danger" onclick="deleteCategory(${cat.id})">Delete</button>
                </td>
            </tr>
        `).join('');
    } catch (error) {
        showError(error);
    }
}

async function deleteCategory(id) {
    const cat = categoriesCache.get(id);
    const ok = await confirmDialog({
        title: 'Delete category',
        message: `Delete "${cat ? cat.name : 'this category'}"?`,
        confirmText: 'Delete',
        danger: true
    });
    if (!ok) return;
    try {
        await apiDelete(`/api/categories/${id}`);
        toast('Category deleted');
        loadCategories();
    } catch (error) {
        showError(error);
    }
}

// One form for add (no id) and edit (id of an existing category).
async function showCategoryForm(id) {
    const existing = id ? categoriesCache.get(id) : null;

    const values = await formDialog({
        title: existing ? 'Edit category' : 'Add category',
        submitText: existing ? 'Save changes' : 'Add category',
        intro: existing ? 'Changing the prefix only affects new product codes. Existing codes stay as they are.' : '',
        fields: [
            { name: 'name', label: 'Name', type: 'text', required: true, value: existing?.name },
            { name: 'prefix', label: 'Code prefix (1-6 letters or digits, e.g. ANT)', type: 'text', required: true, value: existing?.prefix }
        ]
    });
    if (!values) return;

    const body = { name: values.name, prefix: values.prefix };
    try {
        if (existing) {
            await apiPut(`/api/categories/${id}`, body);
            toast('Category updated');
        } else {
            await apiPost('/api/categories', body);
            toast('Category added');
        }
        loadCategories();
    } catch (error) {
        showError(error);
    }
}