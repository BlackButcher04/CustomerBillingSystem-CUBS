-- =====================================================================
-- CUBS - migration V6
-- Discount lines: a unit price may be negative.
--
-- The owner asked for negative prices to be allowed as a discount. Three CHECK
-- constraints from the handover schema reject that, because they assume every
-- amount is positive. They are dropped here.
--
-- What is deliberately kept: ck_sales_doc_amounts still requires subtotal,
-- tax_amount and total_amount to be zero or more, so a discount cannot push a
-- document below zero. A discount is a reduction, not a credit note, and this
-- system does not model credit notes.
-- =====================================================================

-- document_line_item: was CHECK (unit_price >= 0 AND total_price >= 0)
ALTER TABLE document_line_item DROP CONSTRAINT ck_doc_line_money;

-- quotation_transfer_item: was CHECK (unit_price >= 0 AND amount >= 0)
ALTER TABLE quotation_transfer_item DROP CONSTRAINT ck_transfer_item_money;

-- quotation_transfer: was CHECK (total_amount >= 0)
ALTER TABLE quotation_transfer DROP CONSTRAINT ck_transfer_amount;
