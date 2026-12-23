-- The number printed on the supplier's own invoice. Optional.
ALTER TABLE purchases ADD COLUMN supplier_invoice_number VARCHAR(50);

-- The same supplier can't have the same invoice number twice, unless the first one was reversed.
-- lower(...) so "si-100" and "SI-100" count as the same.
CREATE UNIQUE INDEX uq_purchases_supplier_invoice
    ON purchases (supplier_id, lower(supplier_invoice_number))
    WHERE supplier_invoice_number IS NOT NULL AND status <> 'REVERSED';