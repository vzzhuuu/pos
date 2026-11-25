-- An allocation with no batch means the stock was sold before its purchase was entered (cost pending)
ALTER TABLE sale_item_allocations ALTER COLUMN batch_id DROP NOT NULL;

CREATE INDEX idx_alloc_pending ON sale_item_allocations(sale_item_id) WHERE batch_id IS NULL;