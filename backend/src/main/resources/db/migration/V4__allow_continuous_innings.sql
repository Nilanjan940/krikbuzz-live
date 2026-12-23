ALTER TABLE balls
DROP CONSTRAINT balls_innings_check;

ALTER TABLE balls
ADD CONSTRAINT balls_innings_check
CHECK (innings >= 1);

ALTER TABLE match_overs
DROP CONSTRAINT match_overs_innings_check;

ALTER TABLE match_overs
ADD CONSTRAINT match_overs_innings_check
CHECK (innings >= 1);

ALTER TABLE predictions
DROP CONSTRAINT predictions_innings_check;

ALTER TABLE predictions
ADD CONSTRAINT predictions_innings_check
CHECK (innings >= 1);