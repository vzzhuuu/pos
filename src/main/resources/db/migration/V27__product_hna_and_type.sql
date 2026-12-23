-- HNA + PPN per base unit: the price the owner's discount methods work from.
-- Empty for existing products until someone enters it.
ALTER TABLE products ADD COLUMN hna_ppn NUMERIC(12,2) CHECK (hna_ppn >= 0);