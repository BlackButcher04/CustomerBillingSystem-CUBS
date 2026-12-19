-- V23 - the starting customer code format, matching the SQL Accounting example
-- (%3s-%1s%4d rendered as 300-A0001): the 300 prefix, the first letter of the customer name,
-- then a running number padded to four digits.

INSERT INTO customer_code_setting (setting_id, code_prefix, code_format, updated_at)
VALUES (1, '300', '{PREFIX}-{NAME:1}{SEQ:4}', CURRENT_TIMESTAMP);
