-- V19 - the customer code shown on the Maintain Customer list (CUBS_02).
--
-- Until now a customer was identified only by its name. Like SQL Accounting, a customer now gets
-- a short code that is generated from the settings on the Customer code format screen, or typed
-- in by the user when the customer is added. The column is nullable at this point so V20 can
-- backfill the customers that already exist and V21 can make it required afterwards: Firebird
-- does not let a migration insert into a table that the same migration altered, because Flyway
-- runs the whole script in one transaction (the same reason V3/V4 and V14/V15 are split).
--
-- The unique index is the last line of defence: the generator already avoids codes in use, but
-- two users saving at the same moment must not both be given the same code. Codes are stored
-- upper-case by the service, so the plain unique index also rejects a differently-cased duplicate.

ALTER TABLE customer ADD customer_code VARCHAR(30);

CREATE UNIQUE INDEX uq_customer_code ON customer (customer_code);
