-- V17 - a cheque that bounced.
--
-- A bounced cheque is not money: the bills it knocked off must go back to owing. V16 recorded the
-- cheque number; this records that it failed and when, so the payment stops counting and the
-- bills return to the outstanding list. A new payment is then recorded when the money arrives -
-- this migration deliberately offers no way back, because undoing a bounce after a re-payment
-- would apply the same money twice.
--
-- The ERD has no place for either column; docs/schema/deviations.md records the departure.
-- Additive and nullable-safe: every payment already stored is not bounced.

ALTER TABLE payment ADD is_bounced BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE payment ADD bounced_on DATE;
