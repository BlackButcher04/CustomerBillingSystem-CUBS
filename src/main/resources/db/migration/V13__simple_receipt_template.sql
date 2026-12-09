-- The simple official receipt: a half page, chosen from the format dialog like the others.

INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'PAYMENT_RECEIPT', 'Simple Official Receipt', 'SYSTEM', 'A5',
    FALSE, '', ''
);