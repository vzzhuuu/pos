async function renderSettings() {
    const settingsData = await apiGet('/api/settings');
    const settings = settingsData.length > 0 ? settingsData[0] : {
        shopName: '', taxPercentage: 0, lowStockDefaultThreshold: 10,
        receiptFooter: '', reorderBufferDays: 2, currencySymbol: '$'
    };

    document.getElementById('main-content').innerHTML = `
        <h1>Settings</h1>
        <div style="max-width: 400px;">
            <label>Shop Name</label>
            <input type="text" id="settings-shop-name" value="${settings.shopName || ''}"/>

            <label>Tax Percentage</label>
            <input type="number" id="settings-tax" value="${settings.taxPercentage || 0}"/>

            <label>Low Stock Default Threshold</label>
            <input type="number" id="settings-low-stock" value="${settings.lowStockDefaultThreshold || 10}"/>

            <label>Reorder Buffer Days</label>
            <input type="number" id="settings-reorder-buffer" value="${settings.reorderBufferDays || 2}"/>

            <label>Currency Symbol</label>
            <input type="text" id="settings-currency" value="${settings.currencySymbol || '$'}" maxlength="3"/>

            <label>Receipt Footer</label>
            <input type="text" id="settings-receipt-footer" value="${settings.receiptFooter || ''}"/>

            <button onclick="saveSettings(${settings.id || 'null'})" style="margin-top:16px;">Save Settings</button>
        </div>
    `;
}