-- A key sent with each sale/purchase so a repeated request can't post the document twice.
-- Old rows keep NULL, and several NULLs are allowed under UNIQUE.
ALTER TABLE sales     ADD COLUMN idempotency_key VARCHAR(64) UNIQUE;
ALTER TABLE purchases ADD COLUMN idempotency_key VARCHAR(64) UNIQUE;