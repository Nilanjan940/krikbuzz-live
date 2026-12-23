ALTER TABLE matches
DROP CONSTRAINT matches_current_innings_check;

ALTER TABLE matches
ADD CONSTRAINT matches_current_innings_check
CHECK (current_innings >= 1);