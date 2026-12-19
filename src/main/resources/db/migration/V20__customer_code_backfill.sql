-- V20 - give every existing customer the code the new generator would have given it.
--
-- The default format is {PREFIX}-{NAME:1}{SEQ:4} with prefix 300, so each existing customer gets
-- 300-<first letter of its name><4-digit running number>. The running number counts within the
-- first letter, oldest customer first (created_at, then customer_id to break ties), and is
-- padded to four digits. A name that does not start with a letter is grouped under X, which is
-- what the Java generator does too.
--
-- The count is a correlated subquery rather than ROW_NUMBER() so the UPDATE stays a single
-- statement that Firebird 5 accepts without relying on window functions being evaluated before
-- the correlation predicate.

UPDATE customer c
SET customer_code =
    '300-' ||
    CASE WHEN UPPER(SUBSTRING(TRIM(c.customer_name) FROM 1 FOR 1)) BETWEEN 'A' AND 'Z'
         THEN UPPER(SUBSTRING(TRIM(c.customer_name) FROM 1 FOR 1))
         ELSE 'X' END ||
    LPAD(CAST((
        SELECT COUNT(*)
        FROM customer p
        WHERE CASE WHEN UPPER(SUBSTRING(TRIM(p.customer_name) FROM 1 FOR 1)) BETWEEN 'A' AND 'Z'
                   THEN UPPER(SUBSTRING(TRIM(p.customer_name) FROM 1 FOR 1))
                   ELSE 'X' END =
              CASE WHEN UPPER(SUBSTRING(TRIM(c.customer_name) FROM 1 FOR 1)) BETWEEN 'A' AND 'Z'
                   THEN UPPER(SUBSTRING(TRIM(c.customer_name) FROM 1 FOR 1))
                   ELSE 'X' END
          AND (p.created_at < c.created_at
               OR (p.created_at = c.created_at AND p.customer_id <= c.customer_id))
    ) AS VARCHAR(10)), 4, '0')
WHERE customer_code IS NULL;
