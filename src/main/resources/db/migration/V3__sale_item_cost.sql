-- V3: cost of goods per sale line (sum of its batch allocations).

ALTER TABLE sale_items ADD COLUMN cost NUMERIC(14,4) NOT NULL DEFAULT 0;

UPDATE sale_items si
SET cost = COALESCE((SELECT SUM(a.quantity * a.unit_cost)
                     FROM sale_item_allocations a
                     WHERE a.sale_item_id = si.id), 0);