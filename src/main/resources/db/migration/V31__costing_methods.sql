-- Which way HPP live is worked out, and how the reorder point is set. Both are company-wide.
-- The defaults are the plain behaviour, so an install that never touches them still works.
ALTER TABLE settings ADD COLUMN hpp_method VARCHAR(20) NOT NULL DEFAULT 'FIFO'
    CHECK (hpp_method IN ('FIFO', 'AVERAGE', 'LIFO', 'LAST_PURCHASE'));
ALTER TABLE settings ADD COLUMN rop_method VARCHAR(20) NOT NULL DEFAULT 'MANUAL'
    CHECK (rop_method IN ('MANUAL', 'MOVING_AVERAGE'));