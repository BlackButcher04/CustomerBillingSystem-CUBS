-- The simple trade layouts are ordinary templates, so the existing format chooser lists them.
-- Only the quotation is wired to the new renderer so far; the others arrive with their own
-- drawing code and are seeded at that point.

INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'QUOTATION', 'Simple Quotation', 'SYSTEM', 'A4',
    FALSE, '', ''
);
