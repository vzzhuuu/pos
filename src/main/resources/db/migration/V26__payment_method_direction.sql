-- Which way money can move with a method: IN (we receive), OUT (we pay), or BOTH.
ALTER TABLE payment_methods
    ADD COLUMN direction VARCHAR(10) NOT NULL DEFAULT 'BOTH'
        CHECK (direction IN ('IN', 'OUT', 'BOTH'));

-- A customer scans our QR code; we would not pay a supplier that way
UPDATE payment_methods SET direction = 'IN' WHERE code = 'QRIS';