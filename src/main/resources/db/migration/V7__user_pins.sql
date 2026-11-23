ALTER TABLE users
    ADD COLUMN pin_hash VARCHAR(100),
    ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN pin_locked_until TIMESTAMP;