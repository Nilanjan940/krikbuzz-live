package com.krikbuzz.simulator;

import com.krikbuzz.websocket.BallWebSocketHandler;
import com.krikbuzz.ai.AiCommentaryService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class BallSimulatorService {

    private static final String MATCH_ID = "demo";
    private static final int MAX_OVERS = 20;
    private static final int MAX_WICKETS = 10;
    private static final int MAX_LEGAL_BALLS = MAX_OVERS * 6;

    private final JdbcTemplate jdbcTemplate;
    private final BallWebSocketHandler webSocketHandler;
    private final AiCommentaryService aiCommentaryService;

    private static final String[] BATTERS = {
        "Rohit Sharma", "Shubman Gill", "Virat Kohli",
        "Shreyas Iyer", "KL Rahul", "Hardik Pandya",
        "Ravindra Jadeja", "Rishabh Pant", "Axar Patel",
        "Jasprit Bumrah", "Mohammed Siraj"
    };

    private static final String[] BOWLERS = {
        "Mitchell Starc", "Pat Cummins", "Josh Hazlewood",
        "Adam Zampa", "Glenn Maxwell"
    };

    private static final int[] RUN_OPTIONS = {
        0, 0, 1, 1, 1, 2, 2, 3, 4, 4, 4, 6, 6
    };

    public BallSimulatorService(
            JdbcTemplate jdbcTemplate,
            BallWebSocketHandler webSocketHandler,
            AiCommentaryService aiCommentaryService) {
        this.jdbcTemplate = jdbcTemplate;
        this.webSocketHandler = webSocketHandler;
        this.aiCommentaryService = aiCommentaryService;
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 3000)
    @Transactional
    public void generateBall() {

        List<Map<String, Object>> matches = jdbcTemplate.queryForList("""
            SELECT current_innings
            FROM matches
            WHERE id = ? AND status = 'LIVE'
            """, MATCH_ID);

        if (matches.isEmpty()) {
            return;
        }

        int innings = ((Number) matches.get(0)
                .get("current_innings")).intValue();

        Long nextSequence = jdbcTemplate.queryForObject("""
            SELECT COALESCE(MAX(seq), 0) + 1
            FROM balls
            WHERE match_id = ?
            """, Long.class, MATCH_ID);

        Long legalBallsValue = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM balls
            WHERE match_id = ?
              AND innings = ?
              AND is_legal_delivery = TRUE
            """, Long.class, MATCH_ID, innings);

        Long wicketsValue = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM balls
            WHERE match_id = ?
              AND innings = ?
              AND is_wicket = TRUE
            """, Long.class, MATCH_ID, innings);

        Long scoreValue = jdbcTemplate.queryForObject("""
            SELECT COALESCE(SUM(total_runs), 0)
            FROM balls
            WHERE match_id = ?
              AND innings = ?
            """, Long.class, MATCH_ID, innings);

        long sequence = nextSequence == null ? 1 : nextSequence;
        long legalCount = legalBallsValue == null ? 0 : legalBallsValue;
        int wicketsBefore = wicketsValue == null ? 0 : wicketsValue.intValue();
        long scoreBefore = scoreValue == null ? 0 : scoreValue;

        // Defensive check: never generate beyond the innings limit.
        if (legalCount >= MAX_LEGAL_BALLS
                || wicketsBefore >= MAX_WICKETS) {
            finishInnings(innings);
            return;
        }

        int overNumber = (int) (legalCount / 6);
        int ballNumber = (int) (legalCount % 6) + 1;

        Long deliveriesValue = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM balls
            WHERE match_id = ?
              AND innings = ?
              AND over_number = ?
            """, Long.class, MATCH_ID, innings, overNumber);

        long existingDeliveries =
                deliveriesValue == null ? 0 : deliveriesValue;

        jdbcTemplate.update("""
            INSERT INTO match_overs (
                match_id, innings, over_number, status
            )
            VALUES (?, ?, ?, ?)
            ON CONFLICT (match_id, innings, over_number) DO NOTHING
            """,
            MATCH_ID, innings, overNumber,
            existingDeliveries > 0 ? "LOCKED" : "OPEN"
        );

        if (existingDeliveries > 0) {
            createOpenOver(innings, overNumber + 1);
        }

        jdbcTemplate.update("""
            UPDATE match_overs
            SET status = 'LOCKED'
            WHERE match_id = ?
              AND innings = ?
              AND over_number = ?
              AND status = 'OPEN'
            """, MATCH_ID, innings, overNumber);

        ThreadLocalRandom random = ThreadLocalRandom.current();

        // A simplified batting lineup: next batter comes in after a wicket.
        String batsman = BATTERS[Math.min(wicketsBefore, BATTERS.length - 1)];
        String bowler = BOWLERS[overNumber % BOWLERS.length];

        int batterRuns = RUN_OPTIONS[random.nextInt(RUN_OPTIONS.length)];
        int extras = 0;
        String extraType = null;
        boolean legalDelivery = true;

        int extraChance = random.nextInt(20);

        if (extraChance == 0) {
            batterRuns = 0;
            extras = 1;
            extraType = "WIDE";
            legalDelivery = false;
        } else if (extraChance == 1) {
            extras = 1;
            extraType = "NO_BALL";
            legalDelivery = false;
        } else if (extraChance == 2) {
            batterRuns = 0;
            extras = random.nextInt(1, 3);
            extraType = "BYE";
        }

        // This simplified simulator does not generate wickets on illegal balls.
        boolean wicket = legalDelivery && random.nextInt(35) == 0;

        if (wicket) {
            batterRuns = 0;
        }

        int totalRuns = batterRuns + extras;
        String wicketType = wicket ? "BOWLED" : null;

        jdbcTemplate.update("""
            INSERT INTO balls (
                match_id, innings, seq, over_number, ball_number,
                batsman, bowler, batter_runs, extras, total_runs,
                extra_type, is_legal_delivery, is_wicket, wicket_type
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            MATCH_ID, innings, sequence, overNumber, ballNumber,
            batsman, bowler, batterRuns, extras, totalRuns,
            extraType, legalDelivery, wicket, wicketType
        );

        long legalAfter = legalCount + (legalDelivery ? 1 : 0);
        int wicketsAfter = wicketsBefore + (wicket ? 1 : 0);
        long scoreAfter = scoreBefore + totalRuns;

        boolean targetReached = false;

        if (innings == 2) {
            Long firstInningsScore = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(total_runs), 0)
                FROM balls
                WHERE match_id = ?
                  AND innings = 1
                """, Long.class, MATCH_ID);

            long target = (firstInningsScore == null ? 0 : firstInningsScore) + 1;
            targetReached = scoreAfter >= target;
        }

        boolean inningsEnded =
                legalAfter >= MAX_LEGAL_BALLS
                || wicketsAfter >= MAX_WICKETS
                || targetReached;

        boolean overEnded =
                legalDelivery && legalAfter % 6 == 0;

        // Complete the over even if an innings ends partway through it.
        if (overEnded || inningsEnded) {
            Long overRunsValue = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(total_runs), 0)
                FROM balls
                WHERE match_id = ?
                  AND innings = ?
                  AND over_number = ?
                """, Long.class, MATCH_ID, innings, overNumber);

            long overRuns = overRunsValue == null ? 0 : overRunsValue;

            jdbcTemplate.update("""
                UPDATE match_overs
                SET status = 'COMPLETED',
                    result_bucket = ?
                WHERE match_id = ?
                  AND innings = ?
                  AND over_number = ?
                """,
                getBucket(overRuns),
                MATCH_ID, innings, overNumber
            );

            if (overEnded && !inningsEnded) {
                createOpenOver(innings, overNumber + 1);
                createOpenOver(innings, overNumber + 2);
            }
        }

        if (inningsEnded) {
            finishInnings(innings);
        }

        Map<String, Object> savedBall = jdbcTemplate.queryForMap("""
            SELECT id, match_id AS "matchId", innings, seq,
                   over_number AS "overNumber",
                   ball_number AS "ballNumber",
                   batsman, bowler,
                   batter_runs AS "batterRuns",
                   extras, total_runs AS "totalRuns",
                   extra_type AS "extraType",
                   is_legal_delivery AS "legalDelivery",
                   is_wicket AS "wicket",
                   wicket_type AS "wicketType",
                   commentary, created_at AS "createdAt"
            FROM balls
            WHERE match_id = ? AND seq = ?
            """, MATCH_ID, sequence);

        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    webSocketHandler.broadcast(MATCH_ID, savedBall);
                    aiCommentaryService.generateCommentary(MATCH_ID, savedBall);
                }
            }
        );

        System.out.println(
            "Generated ball #" + sequence
            + " | Innings: " + innings
            + " | " + overNumber + "." + ballNumber
            + " | Score: " + scoreAfter
            + " | Wickets: " + wicketsAfter
            + " | Runs: " + totalRuns
            + (wicket ? " | WICKET" : "")
            + (!legalDelivery ? " | " + extraType : "")
        );
    }

    private void finishInnings(int innings) {

        if (innings == 1) {
            jdbcTemplate.update("""
                UPDATE matches
                SET current_innings = 2
                WHERE id = ? AND status = 'LIVE'
                """, MATCH_ID);

            createOpenOver(2, 0);

            System.out.println("First innings completed. Second innings starting.");
        } else {
            jdbcTemplate.update("""
                UPDATE matches
                SET status = 'COMPLETED'
                WHERE id = ?
                """, MATCH_ID);

            System.out.println("Match completed.");
        }
    }

    private void createOpenOver(int innings, int overNumber) {
        jdbcTemplate.update("""
            INSERT INTO match_overs (
                match_id, innings, over_number, status
            )
            VALUES (?, ?, ?, 'OPEN')
            ON CONFLICT (match_id, innings, over_number) DO NOTHING
            """, MATCH_ID, innings, overNumber);
    }

    private String getBucket(long runs) {
        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";
        return "11+";
    }
}