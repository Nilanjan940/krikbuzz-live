CREATE OR REPLACE FUNCTION score_completed_over_predictions()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.status = 'COMPLETED'
       AND OLD.status IS DISTINCT FROM 'COMPLETED'
       AND NEW.result_bucket IS NOT NULL THEN

        UPDATE predictions
        SET points = CASE
            WHEN bucket = NEW.result_bucket THEN 10

            WHEN (
                (bucket = '0-5' AND NEW.result_bucket = '6-10')
                OR
                (bucket = '6-10' AND NEW.result_bucket = '0-5')
                OR
                (bucket = '6-10' AND NEW.result_bucket = '11+')
                OR
                (bucket = '11+' AND NEW.result_bucket = '6-10')
            ) THEN 3

            ELSE 0
        END
        WHERE match_id = NEW.match_id
          AND innings = NEW.innings
          AND over_number = NEW.over_number;

    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_score_completed_over_predictions
AFTER UPDATE OF status, result_bucket
ON match_overs
FOR EACH ROW
EXECUTE FUNCTION score_completed_over_predictions();