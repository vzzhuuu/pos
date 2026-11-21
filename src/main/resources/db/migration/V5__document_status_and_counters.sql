-- Every sale gets a status; existing sales are normal, posted sales
ALTER TABLE sales ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'POSTED';

-- A correction points back at the sale it replaces
ALTER TABLE sales ADD COLUMN reversal_of_id BIGINT REFERENCES sales (id);
CREATE INDEX idx_sales_reversal_of ON sales (reversal_of_id);

-- One row per document type per month, holding the last number handed out
CREATE TABLE document_counters (
                                   doc_type    VARCHAR(30) NOT NULL,
                                   period      VARCHAR(10) NOT NULL,
                                   last_number INT         NOT NULL DEFAULT 0,
                                   PRIMARY KEY (doc_type, period)
);

-- Start each month's counter from the highest number already used,
-- so new sales continue the sequence
INSERT INTO document_counters (doc_type, period, last_number)
SELECT 'SALE',
       to_char(date, 'YYYYMM'),
       MAX(CAST(split_part(sale_code, '-', 2) AS INT))
FROM sales
WHERE sale_code ~ '^[0-9]{8}-[0-9]+$' AND date IS NOT NULL
GROUP BY to_char(date, 'YYYYMM');