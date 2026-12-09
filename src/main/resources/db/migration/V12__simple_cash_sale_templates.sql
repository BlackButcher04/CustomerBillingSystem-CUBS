-- The simple cash sale in two shapes: A4 for a normal bill, A5 for the half page a courier or a
-- counter hands over. Both are ordinary templates, so the format dialog lists them.

INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'CASH_SALE', 'Simple Cash Sale', 'SYSTEM', 'A4',
    FALSE, '', ''
);

INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'CASH_SALE', 'Simple Cash Sale - Half', 'SYSTEM', 'A5',
    FALSE, '', ''
);