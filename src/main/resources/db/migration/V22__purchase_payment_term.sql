-- How a purchase is paid. COD = paid at delivery (the usual case), WEEKLY / MONTHLY = pay later.
ALTER TABLE purchases ADD COLUMN payment_term VARCHAR(20) NOT NULL DEFAULT 'COD';