-- V22 - the single row of settings that drives customer code generation (CUBS_02).
--
-- The format is the same token style as document numbers, but the running number restarts for
-- each rendered prefix (the first letter of the name by default) instead of each period. The
-- prefix is a plain value rather than a GL control account: CUBS has no chart of accounts.
--
-- Same pattern as company_profile: a one-row table whose primary key is pinned to 1, so the
-- settings cannot be duplicated. The seed row is V23, not this file, because Firebird does not
-- let a migration insert into a table that the same migration created.

CREATE TABLE customer_code_setting (
    setting_id       INTEGER PRIMARY KEY,
    code_prefix      VARCHAR(10)  NOT NULL,
    code_format      VARCHAR(100) NOT NULL,
    updated_at       TIMESTAMP,
    updated_by       INTEGER,
    CONSTRAINT ck_customer_code_singleton CHECK (setting_id = 1),
    CONSTRAINT ck_customer_code_prefix CHECK (TRIM(code_prefix) <> ''),
    CONSTRAINT ck_customer_code_format CHECK (TRIM(code_format) <> ''),
    CONSTRAINT fk_customer_code_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (user_id)
);
