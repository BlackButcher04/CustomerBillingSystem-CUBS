-- CUBS_04: a cash sale raised directly carries its own references, the way a quotation does.
-- The ERD defines ref_1/ref_2 on the quotation table only; this is the recorded departure.
-- They belong to cash_sale, the concrete table for a bill, not to the shared sales_document row.

ALTER TABLE cash_sale ADD ref_1 VARCHAR(100);
ALTER TABLE cash_sale ADD ref_2 VARCHAR(100);