-- =====================================================================
-- CUBS - migration V5
-- The customer phone becomes optional.
--
-- The Use Case Spec E-1 reads "Customer name and customer phone are required",
-- and the schema enforced it with NOT NULL. The owner asked for the name to be
-- the only compulsory field, so the column and the validation are relaxed
-- together and the change is recorded in docs/schema/deviations.md.
--
-- The format rule still applies when a phone is supplied: eight to fifteen digits.
-- =====================================================================

ALTER TABLE customer ALTER COLUMN phone DROP NOT NULL;
