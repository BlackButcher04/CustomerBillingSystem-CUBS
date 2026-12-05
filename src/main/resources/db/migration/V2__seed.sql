-- =====================================================================
-- CUBS - seed data, migration V2
-- The initial administrator account is created by DataInitializer so
-- that the password is hashed at runtime with BCrypt.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Role defaults
-- ---------------------------------------------------------------------

-- ADMIN: every module, with the authority that makes sense per module.
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'DASHBOARD', TRUE, FALSE, FALSE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'CUSTOMER', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'QUOTATION', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'CASH_SALES', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'PAYMENT', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'SALES_HISTORY', TRUE, FALSE, FALSE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'REPORT_TEMPLATE', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'USER_MANAGEMENT', TRUE, TRUE, TRUE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'PAYMENT_TYPE', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'DOCUMENT_NUMBER', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'COMPANY_PROFILE', TRUE, TRUE, TRUE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'ACCESS_CONTROL', TRUE, TRUE, TRUE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('ADMIN', 'AUDIT_TRAIL', TRUE, FALSE, FALSE, FALSE);

-- USER: sales and customer work, plus personal report templates.
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'DASHBOARD', TRUE, FALSE, FALSE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'CUSTOMER', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'QUOTATION', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'CASH_SALES', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'PAYMENT', TRUE, TRUE, TRUE, TRUE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'SALES_HISTORY', TRUE, FALSE, FALSE, FALSE);
INSERT INTO role_access_control (role_code, module_code, can_view, can_add, can_edit, can_delete)
VALUES ('USER', 'REPORT_TEMPLATE', TRUE, TRUE, TRUE, TRUE);

-- ---------------------------------------------------------------------
-- Company profile (singleton)
-- ---------------------------------------------------------------------

INSERT INTO company_profile (
    company_id, company_name, registration_number, address,
    phone_number, email
) VALUES (
    1,
    'CUBS Demo Sdn Bhd',
    '202601000001',
    '12 Jalan Teknologi 3/4, Taman Sains Selangor, 47810 Petaling Jaya, Selangor',
    '03-1234 5678',
    'hello@cubs.example'
);

-- ---------------------------------------------------------------------
-- Payment types
-- ---------------------------------------------------------------------

INSERT INTO payment_type (code, type_name, description, status)
VALUES ('CASH', 'Cash', 'Cash received at the counter.', 'ACTIVE');
INSERT INTO payment_type (code, type_name, description, status)
VALUES ('CHEQUE', 'Cheque', 'Cheque payment, cleared by the bank.', 'ACTIVE');
INSERT INTO payment_type (code, type_name, description, status)
VALUES ('TRANSFER', 'Bank Transfer', 'Online or interbank transfer.', 'ACTIVE');
INSERT INTO payment_type (code, type_name, description, status)
VALUES ('CARD', 'Credit Card', 'Card payment through the terminal.', 'ACTIVE');

-- ---------------------------------------------------------------------
-- Document number settings
-- ---------------------------------------------------------------------

INSERT INTO document_number_setting (
    doc_type, doc_prefix, number_format, running_number, reset_period, status
) VALUES (
    'QUOTATION', 'QT', 'QT-{YYYY}{MM}-{SEQ:4}', 0, 'MONTHLY', 'ACTIVE'
);
INSERT INTO document_number_setting (
    doc_type, doc_prefix, number_format, running_number, reset_period, status
) VALUES (
    'CASH_SALE', 'CS', 'CS-{YYYY}{MM}-{SEQ:4}', 0, 'MONTHLY', 'ACTIVE'
);
INSERT INTO document_number_setting (
    doc_type, doc_prefix, number_format, running_number, reset_period, status
) VALUES (
    'PAYMENT', 'PM', 'PM-{YYYY}{MM}-{SEQ:4}', 0, 'MONTHLY', 'ACTIVE'
);

-- ---------------------------------------------------------------------
-- System report templates (columns are added by the report module)
-- ---------------------------------------------------------------------

INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'QUOTATION', 'Standard Quotation', 'SYSTEM', 'A4', TRUE,
    'Quotation', 'Thank you. This quotation is valid until the stated date.'
);
INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'CASH_SALE', 'Standard Cash Sale', 'SYSTEM', 'A5', TRUE,
    'Cash Sale', 'Thank you for your business.'
);
INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'PAYMENT_RECEIPT', 'Standard Payment Receipt', 'SYSTEM', 'FULL_A5', TRUE,
    'Official Receipt', 'This is a computer-generated receipt.'
);
INSERT INTO report_template (
    template_key, template_name, template_scope, paper_size,
    is_default, header_text, footer_text
) VALUES (
    'SALES_HISTORY', 'Standard Sales History', 'SYSTEM', 'A4', TRUE,
    'Sales History', 'Report generated by CUBS.'
);
