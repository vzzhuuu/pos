// Settings section: the shop's own bank accounts (where transfers, QRIS and cheques land).
// These are just labels the owner keeps up to date. Nothing here talks to a bank.
let shopAccounts = [];

async function renderAccountsSection() {
    const box = document.getElementById('accounts-section');
    if (!box) return;
    try {
        shopAccounts = await apiGet('/api/payment-accounts/all');
    } catch (error) {
        showError(error);
        return;
    }
    if (document.getElementById('accounts-section') !== box) return;   // they moved to another page meanwhile

    const rows = shopAccounts.map((a, index) => `
        <tr>
            <td>${escapeHtml(a.name)}${a.primary ? ' <strong>(main)</strong>' : ''}</td>
            <td>${escapeHtml(a.bankName || '-')}</td>
            <td>${escapeHtml(a.accountNumber || '-')}</td>
            <td>${escapeHtml(a.accountHolder || '-')}</td>
            <td>${a.active ? 'Active' : 'Inactive'}</td>
            <td><button class="btn-small" onclick="editShopAccount(${index})">Edit</button></td>
        </tr>`).join('');

    box.innerHTML = `
        <div class="page-actions">
            <h2 style="margin: 0;">Shop bank accounts</h2>
            <span class="spacer"></span>
            <button onclick="addShopAccount()">Add account</button>
        </div>
        <p>Where money lands when a customer pays by transfer, QRIS or cheque. Choosing one on a payment is a label only.</p>
        <table class="data-table">
            <thead>
                <tr><th>Name</th><th>Bank</th><th>Account number</th><th>Holder</th><th>Status</th><th></th></tr>
            </thead>
            <tbody>${rows || '<tr><td colspan="6">No accounts yet.</td></tr>'}</tbody>
        </table>
    `;
}

function shopAccountFields(a) {
    const yesNo = [{ value: 'yes', label: 'Yes' }, { value: 'no', label: 'No' }];
    return [
        { name: 'name', label: 'Name (what staff see)', required: true, value: a?.name, placeholder: 'e.g. BCA main' },
        { name: 'bankName', label: 'Bank', value: a?.bankName },
        { name: 'accountNumber', label: 'Account number', value: a?.accountNumber },
        { name: 'accountHolder', label: 'Account holder', value: a?.accountHolder },
        { name: 'active', label: 'Active', type: 'select', options: yesNo,
            value: a && !a.active ? 'no' : 'yes' },
        { name: 'primary', label: 'Main account (preselected on payments)', type: 'select', options: yesNo,
            value: a?.primary ? 'yes' : 'no', visible: v => v.active === 'yes' }
    ];
}

function shopAccountBody(values) {
    return {
        name: values.name,
        bankName: values.bankName || null,
        accountNumber: values.accountNumber || null,
        accountHolder: values.accountHolder || null,
        primary: values.primary === 'yes',
        active: values.active === 'yes'
    };
}

async function addShopAccount() {
    const values = await formDialog({ title: 'Add bank account', submitText: 'Add', fields: shopAccountFields(null) });
    if (!values) return;
    try {
        await apiPost('/api/payment-accounts', shopAccountBody(values));
        toast('Account added');
        renderAccountsSection();
    } catch (error) {
        showError(error);
    }
}

async function editShopAccount(index) {
    const account = shopAccounts[index];
    const values = await formDialog({ title: 'Edit bank account', fields: shopAccountFields(account) });
    if (!values) return;
    try {
        await apiPut(`/api/payment-accounts/${account.id}`, shopAccountBody(values));
        toast('Account saved');
        renderAccountsSection();
    } catch (error) {
        showError(error);
    }
}