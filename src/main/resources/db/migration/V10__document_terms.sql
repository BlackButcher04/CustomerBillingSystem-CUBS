-- The printed terms belong to the document, not to the company: one quotation may be valid
-- for a week and the next for a month, and a cash sale may print different cheque instructions.
-- All four columns are optional and free text; nothing computes from them.

ALTER TABLE sales_document ADD payment_terms VARCHAR(100);
ALTER TABLE sales_document ADD delivery_terms VARCHAR(100);
ALTER TABLE sales_document ADD validity_text VARCHAR(150);
ALTER TABLE sales_document ADD notes_text VARCHAR(500);