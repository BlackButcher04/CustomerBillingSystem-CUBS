-- CUBS_05: the cheque a bill was paid with, recorded on the payment.
-- The ERD has no place for it; docs/schema/deviations.md records the departure.
-- Nullable and additive: a cash or card payment leaves it empty, and every payment already
-- stored, and every report that ignores the column, is unaffected.

ALTER TABLE payment ADD cheque_number VARCHAR(50);
