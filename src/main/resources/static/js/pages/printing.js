// Printing basics shared by every printed document: the date format, the hidden-frame print,
// and a registry of "layouts" (functions that turn data into HTML).
//
// Plug-in rule: a printed document = data in, HTML out, looked up by name.
// Base layouts register with registerBasePrintLayout and are used when nothing else is registered
// under the same name. A customised build or plug-in calls registerPrintLayout and wins,
// whichever script loads first.

const DOC_MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

// The owner's date format for anything printed: 27Nov2026
function formatDocDate(value) {
    if (!value) return '';
    const [year, month, day] = String(value).slice(0, 10).split('-');
    if (!year || !month || !day) return '';
    return `${day}${DOC_MONTHS[Number(month) - 1]}${year}`;
}

function sumOf(list, pick) {
    return list.reduce((sum, item) => sum + Number(pick(item) || 0), 0);
}

// ---------- layout registry ----------

const printLayouts = {};         // name -> layout(data, shop) returning HTML
const customPrintLayouts = {};   // names a plug-in or custom build registered

// A custom layout always wins over the base one.
function registerPrintLayout(name, layout) {
    customPrintLayouts[name] = layout;
}

// The built-in layout, used only when no custom one exists.
function registerBasePrintLayout(name, layout) {
    printLayouts[name] = layout;
}

function printLayout(name) {
    const layout = customPrintLayouts[name] || printLayouts[name];
    if (!layout) throw new Error(`No print layout named "${name}"`);
    return layout;
}

// ---------- printing ----------

const PRINT_CSS = `
    @page { size: A4 portrait; margin: 14mm; }
    body { font-family: Arial, sans-serif; font-size: 12px; color: #000; }
    .shop { font-size: 14px; font-weight: bold; }
    h1 { font-size: 18px; margin: 2px 0 10px; }
    h2 { font-size: 13px; margin: 14px 0 2px; }
    table { width: 100%; border-collapse: collapse; margin: 4px 0 8px; }
    th, td { border-bottom: 1px solid #999; padding: 4px 6px; text-align: left; vertical-align: top; }
    th { background: #eee; }
    .num { text-align: right; white-space: nowrap; }
    .total td { font-weight: bold; border-top: 2px solid #000; }
    .meta { width: auto; }
    .meta td { border: 0; padding: 1px 14px 1px 0; }
    .small { font-size: 10px; color: #444; }
    .stamp { border: 2px solid #b00; color: #b00; font-weight: bold; padding: 2px 8px; display: inline-block; margin-left: 12px; }
    .statement { margin: 14px 0; line-height: 1.5; }
    .sign { display: flex; gap: 40px; margin-top: 64px; }
    .sign div { flex: 1; border-top: 1px solid #000; padding-top: 4px; text-align: center; }
`;

// Prints a finished HTML body from a hidden frame, so no pop-up can be blocked.
// A layout may include its own <style> in the body to change the look.
function printHtml(title, body) {
    const frame = document.createElement('iframe');
    frame.style.cssText = 'position: fixed; right: 0; bottom: 0; width: 0; height: 0; border: 0;';
    document.body.appendChild(frame);
    const doc = frame.contentWindow.document;
    doc.open();
    doc.write(`<html><head><title>${escapeHtml(title)}</title><style>${PRINT_CSS}</style></head><body>${body}</body></html>`);
    doc.close();
    frame.contentWindow.onafterprint = () => frame.remove();
    setTimeout(() => { frame.contentWindow.focus(); frame.contentWindow.print(); }, 150);
    setTimeout(() => frame.remove(), 120000);   // in case the print dialog never reports back
}

async function printShopName() {
    try {
        const settings = await apiGet('/api/settings');
        return (settings[0] && settings[0].shopName) || '';
    } catch (error) {
        return '';   // a printout without the shop name is better than none
    }
}