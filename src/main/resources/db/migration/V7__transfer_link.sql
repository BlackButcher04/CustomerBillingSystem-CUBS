-- =====================================================================
-- CUBS - migration V7
-- Record which cash sale a transfer produced.
--
-- quotation_transfer recorded that a quotation was transferred, when, and for how
-- much, but not what it created. That is why neither document could show where it
-- came from: the link did not exist in the data.
--
-- With this column a quotation can list the bills it produced, and a bill can name
-- the quotation it came from.
-- =====================================================================

ALTER TABLE quotation_transfer ADD cash_sale_id INTEGER;

ALTER TABLE quotation_transfer ADD CONSTRAINT fk_transfer_cash_sale
    FOREIGN KEY (cash_sale_id) REFERENCES sales_document (document_id);

CREATE INDEX idx_transfer_cash_sale ON quotation_transfer (cash_sale_id);
