-- Duplicates differing only by capital letters count as duplicates ("Panadol" = "panadol").
CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name));
CREATE UNIQUE INDEX uq_suppliers_name ON suppliers (lower(name));
CREATE UNIQUE INDEX uq_products_code ON products (lower(code)) WHERE code IS NOT NULL AND code <> '';
CREATE UNIQUE INDEX uq_product_units_name ON product_units (product_id, lower(unit_name));