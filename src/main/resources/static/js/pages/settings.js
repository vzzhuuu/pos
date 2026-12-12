let currentSettingsId = null;

async function renderSettings() {
    let settingsData;
    try {
        settingsData = await apiGet('/api/settings');
    } catch (error) {
        showError(error);
        return;
    }
    if (settingsData.length === 0) {
        document.getElementById('main-content').innerHTML = `
            <div class="page-actions"><h1>Settings</h1></div>
            <div class="banner banner-warning">No shop settings exist yet. They are created when the database is set up.</div>`;
        return;
    }
    const s = settingsData[0];
    currentSettingsId = s.id;
    const editable = can('MANAGE_SETTINGS');
    const disabled = editable ? '' : 'disabled';

    document.getElementById('main-content').innerHTML = `
        <div class="page-actions">
            <h1>Settings</h1>
        </div>
        ${editable ? '' : '<div class="banner banner-info">You can view these settings but not change them.</div>'}
        <form id="settings-form" onsubmit="saveSettings(event)" novalidate style="max-width: 460px;">
            <h2>Shop</h2>
            <label for="settings-shop-name">Shop name *</label>
            <input type="text" id="settings-shop-name" value="${escapeHtml(s.shopName ?? '')}" ${disabled}/>

            <label for="settings-receipt-footer">Receipt footer</label>
            <input type="text" id="settings-receipt-footer" value="${escapeHtml(s.receiptFooter ?? '')}"
                   placeholder="e.g. Thank you for shopping with us" ${disabled}/>

            <label for="settings-currency">Currency symbol</label>
            <input type="text" id="settings-currency" value="${escapeHtml(s.currencySymbol ?? '')}" maxlength="3" ${disabled}/>

            <h2 style="margin-top:24px;">Sales</h2>
            <label for="settings-tax">Tax percentage (0 to 100)</label>
            <input type="number" id="settings-tax" value="${s.taxPercentage ?? 0}" min="0" max="100" step="any" ${disabled}/>

            <h2 style="margin-top:24px;">Stock</h2>
            <label for="settings-low-stock">Default low-stock alert level</label>
            <input type="number" id="settings-low-stock" value="${s.lowStockDefaultThreshold ?? 10}" min="0" ${disabled}/>

            <label for="settings-reorder-buffer">Reorder buffer (days)</label>
            <input type="number" id="settings-reorder-buffer" value="${s.reorderBufferDays ?? 2}" min="0" ${disabled}/>

            <label for="settings-near-expiry">Warn when stock expires within (days)</label>
            <input type="number" id="settings-near-expiry" value="${s.nearExpiryDays ?? 90}" min="1" max="730" ${disabled}/>
            
            <div class="field-error" id="settings-error"></div>
            ${editable ? '<button type="submit" style="margin-top:16px;">Save settings</button>' : ''}
        </form>
        ${editable ? '<div id="backup-section" style="max-width: 460px; margin-top: 32px;"></div>' : ''}
        ${editable ? '<div id="accounts-section" style="max-width: 760px; margin-top: 32px;"></div>' : ''}
    `;
    if (editable) {
        await renderBackupSection();
        await renderAccountsSection();
    }
}

async function saveSettings(event) {
    event.preventDefault();
    const errorBox = document.getElementById('settings-error');
    errorBox.textContent = '';

    const shopName = document.getElementById('settings-shop-name').value.trim();
    const tax = parseFloat(document.getElementById('settings-tax').value);
    const lowStock = parseInt(document.getElementById('settings-low-stock').value, 10);
    const buffer = parseInt(document.getElementById('settings-reorder-buffer').value, 10);
    const nearExpiry = parseInt(document.getElementById('settings-near-expiry').value, 10);

    if (!shopName) { errorBox.textContent = 'Shop name cannot be empty'; return; }
    if (isNaN(tax) || tax < 0 || tax > 100) { errorBox.textContent = 'Tax must be between 0 and 100'; return; }
    if (isNaN(lowStock) || lowStock < 0) { errorBox.textContent = 'The low-stock level cannot be negative'; return; }
    if (isNaN(buffer) || buffer < 0) { errorBox.textContent = 'The reorder buffer cannot be negative'; return; }
    if (isNaN(nearExpiry) || nearExpiry < 1 || nearExpiry > 730) { errorBox.textContent = 'Near-expiry days must be between 1 and 730'; return; }

    try {
        await apiPut(`/api/settings/${currentSettingsId}`, {
            shopName,
            taxPercentage: tax,
            lowStockDefaultThreshold: lowStock,
            reorderBufferDays: buffer,
            nearExpiryDays: nearExpiry,
            currencySymbol: document.getElementById('settings-currency').value.trim(),
            receiptFooter: document.getElementById('settings-receipt-footer').value.trim()
        });
        toast('Settings saved');
    } catch (error) {
        showError(error);
    }
}