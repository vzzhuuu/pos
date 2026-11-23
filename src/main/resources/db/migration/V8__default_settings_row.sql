-- Every install needs exactly one settings row: the settings screen edits it
-- and sales read the tax rate from it. Existing databases already have one, so this does nothing there.
INSERT INTO settings (shop_name, tax_percentage, receipt_footer)
SELECT 'My Shop', 0, 'Thank you for your purchase'
    WHERE NOT EXISTS (SELECT 1 FROM settings);