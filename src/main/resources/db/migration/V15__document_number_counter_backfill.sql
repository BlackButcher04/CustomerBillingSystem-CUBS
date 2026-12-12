-- V15 - give every existing document-number setting a counter for the period that is running now,
-- so numbering continues where it left off instead of restarting at one.
--
-- next_number is the number that will be issued next: the old running_number + 1, unless the
-- period has already rolled over, in which case the new period starts at one and the old value
-- belonged to a period this migration cannot reconstruct (V14 onwards keeps it).

INSERT INTO document_number_counter (setting_id, period_start, next_number, updated_at)
SELECT s.setting_id,
       CASE WHEN s.reset_period = 'MONTHLY'
            THEN CURRENT_DATE - (EXTRACT(DAY FROM CURRENT_DATE) - 1)
            ELSE CAST(EXTRACT(YEAR FROM CURRENT_DATE) || '-01-01' AS DATE)
       END,
       CASE
           WHEN s.last_reset_at IS NULL THEN s.running_number + 1
           WHEN s.reset_period = 'MONTHLY'
                AND s.last_reset_at < CURRENT_DATE - (EXTRACT(DAY FROM CURRENT_DATE) - 1) THEN 1
           WHEN s.reset_period = 'YEARLY'
                AND s.last_reset_at < CAST(EXTRACT(YEAR FROM CURRENT_DATE) || '-01-01' AS DATE) THEN 1
           ELSE s.running_number + 1
       END,
       CURRENT_TIMESTAMP
FROM document_number_setting s;
