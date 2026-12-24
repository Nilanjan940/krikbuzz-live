-- V6: Limit current match state to four innings while preserving legacy archived history.

UPDATE matches
SET current_innings = 4
WHERE id = 'demo'
  AND status = 'COMPLETED'
  AND current_innings > 4;

ALTER TABLE matches
    DROP CONSTRAINT IF EXISTS matches_current_innings_check;

ALTER TABLE matches
    ADD CONSTRAINT matches_current_innings_check
    CHECK (current_innings BETWEEN 1 AND 4);
