-- V5: Match formats, lifecycle and fixture metadata

ALTER TABLE matches
    ADD COLUMN format VARCHAR(10) NOT NULL DEFAULT 'T20',
    ADD COLUMN overs_per_innings INTEGER NOT NULL DEFAULT 20,
    ADD COLUMN series_name VARCHAR(150),
    ADD COLUMN venue VARCHAR(200),
    ADD COLUMN scheduled_at TIMESTAMPTZ,
    ADD COLUMN completed_at TIMESTAMPTZ,
    ADD COLUMN result TEXT,
    ADD COLUMN winner VARCHAR(100),
    ADD COLUMN simulation_enabled BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE matches
    ADD CONSTRAINT matches_format_check
        CHECK (format IN ('T20', 'ODI', 'TEST')),
    ADD CONSTRAINT matches_overs_check
        CHECK (overs_per_innings BETWEEN 1 AND 150);

ALTER TABLE matches
    DROP CONSTRAINT matches_status_check;

ALTER TABLE matches
    ADD CONSTRAINT matches_status_check
        CHECK (status IN ('SCHEDULED', 'LIVE', 'COMPLETED', 'ABANDONED'));

-- The old demo was an endless simulation, not a real completed fixture.
-- Preserve every delivery, innings, over and prediction.
UPDATE matches
SET status = 'COMPLETED',
    simulation_enabled = FALSE,
    completed_at = CURRENT_TIMESTAMP,
    result = 'Legacy demonstration archived'
WHERE id = 'demo';

-- Existing records are historical/testing data.
-- New fixtures will explicitly enable simulation.
UPDATE matches
SET simulation_enabled = FALSE
WHERE id <> 'demo';

CREATE INDEX idx_matches_history
    ON matches(status, format, created_at DESC);

CREATE INDEX idx_matches_simulation
    ON matches(simulation_enabled, status);
