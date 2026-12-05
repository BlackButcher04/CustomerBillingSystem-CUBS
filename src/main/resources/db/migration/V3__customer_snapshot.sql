-- =====================================================================
-- CUBS - migration V3
-- Snapshot the customer's details onto the sales document.
--
-- Two problems this fixes.
--
-- 1. CUBS_03 step 3 says "the customer name may still be changed on the form",
--    but sales_document only linked to customer_id, so a document had no name of
--    its own to change.
-- 2. Renaming a customer used to rewrite the printout of every document that
--    referred to them, including ones already issued. A document now carries the
--    details as they stood when it was saved.
--
-- Schema change only. The backfill is V4 because Firebird will not let a DML
-- statement see a column that ALTER added in the same transaction.
-- =====================================================================

ALTER TABLE sales_document ADD customer_name      VARCHAR(100);
ALTER TABLE sales_document ADD customer_address   VARCHAR(250);
ALTER TABLE sales_document ADD customer_attention VARCHAR(100);
