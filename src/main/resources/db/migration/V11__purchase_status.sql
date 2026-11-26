-- Purchases get the same document status as sales. Everything that exists today is POSTED.
ALTER TABLE purchases ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'POSTED';