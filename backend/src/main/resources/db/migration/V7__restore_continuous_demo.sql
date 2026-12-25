-- V7: Restore the mandatory continuously running demonstration match.

-- Restore support for an unlimited number of innings.
ALTER TABLE matches
    DROP CONSTRAINT IF EXISTS matches_current_innings_check;

ALTER TABLE matches
    ADD CONSTRAINT matches_current_innings_check
    CHECK (current_innings >= 1);

-- Reactivate the demo from a clean first innings.
-- Production inspection confirmed that it has no historical deliveries.
UPDATE matches
SET status = 'LIVE',
    current_innings = 1,
    format = 'T20',
    overs_per_innings = 20,
    simulation_enabled = TRUE,
    started_at = COALESCE(started_at, CURRENT_TIMESTAMP),
    completed_at = NULL,
    result = NULL,
    winner = NULL
WHERE id = 'demo';