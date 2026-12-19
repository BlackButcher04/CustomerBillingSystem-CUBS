-- V21 - every customer now has a code (V19 added the column, V20 filled it).
--
-- Separate from V20 for the Firebird reason described in V19: the UPDATE and the NOT NULL change
-- cannot share one transaction safely when the column values must be read back.

ALTER TABLE customer ALTER COLUMN customer_code SET NOT NULL;
