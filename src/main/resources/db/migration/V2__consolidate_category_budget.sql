-- Category-Budget Consolidation Migration
-- Adds default_budget_amount to categories, migrates existing data, removes budget_id, adds optimized index

-- 1. Add default_budget_amount column to categories table
ALTER TABLE categories ADD COLUMN IF NOT EXISTS default_budget_amount NUMERIC(12,2);

-- 2. Migrate existing data: Set default_budget_amount from the most recent budget for each category
UPDATE categories 
SET default_budget_amount = (
    SELECT amount FROM budgets 
    WHERE category_id = categories.id 
    ORDER BY year DESC, month DESC 
    LIMIT 1
);

-- 3. Remove redundant budget_id column from categories
ALTER TABLE categories DROP COLUMN IF EXISTS budget_id;

-- 4. Add optimized index for budget lookups by category and period
-- Note: Index idx_budgets_user_category_period already exists in schema, adding category-specific index
CREATE INDEX IF NOT EXISTS idx_budgets_category_period 
ON budgets(category_id, year, month);
