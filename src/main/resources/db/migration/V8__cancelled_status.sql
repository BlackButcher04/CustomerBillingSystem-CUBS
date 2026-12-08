-- =====================================================================
-- CUBS - migration V8
-- A cash sale can be cancelled (voided).
--
-- The schema allowed exactly six statuses, and none of them meant "this bill was
-- withdrawn". A cancelled bill must stay in the register, because its number was
-- issued, but it must never be offered for payment or transferred.
--
-- outstandingFor() already filters to CASH_SALES and PARTIALLY_PAID, so a
-- CANCELLED bill drops out of the payment list without a query change.
-- =====================================================================

ALTER TABLE sales_document DROP CONSTRAINT ck_sales_doc_status;

ALTER TABLE sales_document ADD CONSTRAINT ck_sales_doc_status CHECK (status IN (
    'QUOTATION', 'PARTIALLY_TRANSFERRED', 'TRANSFERRED',
    'CASH_SALES', 'PARTIALLY_PAID', 'PAID',
    'CANCELLED'
));
