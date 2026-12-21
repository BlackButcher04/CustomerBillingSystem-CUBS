-- The simple A4 layouts print the template footer in the closing block (B) of a quotation
-- and the terms block (D) of a cash sale. Seed the standard wording so an existing layout
-- shows the same message it showed before the footer became editable. A non-empty footer is
-- never overwritten, and the half page, receipt and field-list layouts are left alone.

UPDATE report_template
SET footer_text =
    'We hope that our quotation is favourable to you and looking forward to receive your valued orders in due course.'
    || ASCII_CHAR(10) || 'Thank and regards.'
WHERE template_scope = 'SYSTEM'
  AND template_key = 'QUOTATION'
  AND template_name = 'Simple Quotation'
  AND (footer_text IS NULL OR TRIM(footer_text) = '');

UPDATE report_template
SET footer_text =
    'Note :' || ASCII_CHAR(10)
    || '1. All cheques should be crossed and made payable to '
    || COALESCE((SELECT company_name FROM company_profile WHERE company_id = 1), 'Yours Company')
    || '.' || ASCII_CHAR(10)
    || '2. Goods sold are neither returnable nor refundable.'
WHERE template_scope = 'SYSTEM'
  AND template_key = 'CASH_SALE'
  AND template_name = 'Simple Cash Sale'
  AND (footer_text IS NULL OR TRIM(footer_text) = '');
