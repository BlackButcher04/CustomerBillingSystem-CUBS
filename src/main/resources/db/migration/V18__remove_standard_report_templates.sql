-- Retire the legacy "Standard" layouts for quotations, cash sales and receipts.
-- The Sales History layout is deliberately left as it is.
--
-- A printed document keeps its stored layout: only the link to the removed template is cleared,
-- so the foreign key does not retain a layout the user asked to remove.
UPDATE document_print_snapshot
SET template_id = NULL
WHERE template_id IN (
    SELECT template_id
    FROM report_template
    WHERE template_scope = 'SYSTEM'
      AND template_name IN ('Standard Quotation', 'Standard Cash Sale', 'Standard Payment Receipt')
);

DELETE FROM report_template
WHERE template_scope = 'SYSTEM'
  AND template_name IN ('Standard Quotation', 'Standard Cash Sale', 'Standard Payment Receipt');

-- The Simple layouts take over as the system defaults for the three affected types.
UPDATE report_template
SET is_default = FALSE
WHERE template_scope = 'SYSTEM'
  AND template_key IN ('QUOTATION', 'CASH_SALE', 'PAYMENT_RECEIPT');

UPDATE report_template
SET is_default = TRUE
WHERE template_scope = 'SYSTEM'
  AND (
      (template_key = 'QUOTATION' AND template_name = 'Simple Quotation')
      OR (template_key = 'CASH_SALE' AND template_name = 'Simple Cash Sale')
      OR (template_key = 'PAYMENT_RECEIPT' AND template_name = 'Simple Official Receipt')
  );
