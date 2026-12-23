CREATE TABLE pharmacy_product_info (
    product_id    BIGINT PRIMARY KEY REFERENCES products(id) ON DELETE CASCADE,
    product_type  VARCHAR(10) NOT NULL CHECK (product_type IN ('OTC', 'ETC'))
);