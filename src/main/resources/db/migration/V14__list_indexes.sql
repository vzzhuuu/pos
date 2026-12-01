-- The history lists filter by month and sort newest first (sales.date already has an index from V1)
CREATE INDEX idx_purchases_date ON purchases (date);
CREATE INDEX idx_debts_due_date ON debts (due_date);