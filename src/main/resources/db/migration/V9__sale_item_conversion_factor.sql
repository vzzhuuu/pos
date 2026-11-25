-- Each sale line remembers the conversion factor it was sold with, so changing a unit's factor
-- later only affects new sales. Existing lines take the unit's current factor.
ALTER TABLE sale_items ADD COLUMN conversion_factor INT NOT NULL DEFAULT 1;

UPDATE sale_items
SET conversion_factor = product_units.conversion_factor
    FROM product_units
WHERE sale_items.product_unit_id = product_units.id;