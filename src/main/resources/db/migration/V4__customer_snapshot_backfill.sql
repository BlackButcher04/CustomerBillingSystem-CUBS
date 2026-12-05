-- =====================================================================
-- CUBS - migration V4
-- Backfill the customer snapshot added by V3, and index it.
--
-- Separate from V3 on purpose: Firebird raises "column unknown" when a DML
-- statement in the same transaction refers to a column that ALTER added there.
-- A migration of its own gives the backfill a transaction where the columns
-- already exist.
--
-- Existing documents take the customer details that apply today, which is the
-- closest thing to the truth available for rows written before V3.
-- =====================================================================

UPDATE sales_document sd
SET customer_name = (SELECT c.customer_name FROM customer c WHERE c.customer_id = sd.customer_id)
WHERE sd.customer_name IS NULL;

UPDATE sales_document sd
SET customer_address = (SELECT c.address FROM customer c WHERE c.customer_id = sd.customer_id)
WHERE sd.customer_address IS NULL;

UPDATE sales_document sd
SET customer_attention = (SELECT c.attention FROM customer c WHERE c.customer_id = sd.customer_id)
WHERE sd.customer_attention IS NULL;

CREATE INDEX idx_sales_doc_customer_name ON sales_document (customer_name);
