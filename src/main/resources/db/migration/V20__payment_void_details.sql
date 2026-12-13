-- A receipt is never deleted. Voiding keeps it (status REVERSED) and records who, when and why.

ALTER TABLE payments ADD COLUMN reversed_at    TIMESTAMP;
ALTER TABLE payments ADD COLUMN reversed_by    VARCHAR(100);
ALTER TABLE payments ADD COLUMN reverse_reason VARCHAR(255);