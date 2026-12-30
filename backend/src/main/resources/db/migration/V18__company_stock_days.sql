ALTER TABLE companies ADD COLUMN stock_days INTEGER;
ALTER TABLE companies ADD CONSTRAINT companies_stock_days_check CHECK (stock_days BETWEEN 1 AND 365);
