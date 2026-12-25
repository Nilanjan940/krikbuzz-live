package com.krikbuzz.simulator;

import com.krikbuzz.ai.AiCommentaryService;
import com.krikbuzz.websocket.BallWebSocketHandler;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class BallSimulatorService {

    private static final int MAX_WICKETS = 10;
    private static final int TEST_SIMULATION_OVERS = 90;

    private final JdbcTemplate jdbcTemplate;
    private final BallWebSocketHandler webSocketHandler;
    private final AiCommentaryService aiCommentaryService;

    private final Map<String, BattingState> inningsStates =
            new ConcurrentHashMap<>();

    private static final String[] INDIA_BATTERS = {
        "Rohit Sharma", "Shubman Gill", "Virat Kohli",
        "Shreyas Iyer", "KL Rahul", "Hardik Pandya",
        "Ravindra Jadeja", "Rishabh Pant", "Axar Patel",
        "Jasprit Bumrah", "Mohammed Siraj"
    };

    private static final String[] AUSTRALIA_BATTERS = {
        "Travis Head", "David Warner", "Steve Smith",
        "Marnus Labuschagne", "Glenn Maxwell",
        "Mitchell Marsh", "Alex Carey", "Pat Cummins",
        "Mitchell Starc", "Josh Hazlewood", "Adam Zampa"
    };

    private static final String[] INDIA_BOWLERS = {
        "Jasprit Bumrah", "Mohammed Siraj",
        "Mohammed Shami", "Ravindra Jadeja", "Kuldeep Yadav"
    };

    private static final String[] AUSTRALIA_BOWLERS = {
        "Mitchell Starc", "Pat Cummins",
        "Josh Hazlewood", "Adam Zampa", "Glenn Maxwell"
    };

    private static final String[] GENERIC_BATTERS = {
        "Opening Batter 1", "Opening Batter 2", "Top Order 3",
        "Top Order 4", "Middle Order 5", "All-rounder 6",
        "All-rounder 7", "Wicketkeeper 8", "Bowler 9",
        "Bowler 10", "Bowler 11"
    };

    private static final String[] GENERIC_BOWLERS = {
        "Fast Bowler 1", "Fast Bowler 2",
        "Fast Bowler 3", "Spin Bowler 1", "Spin Bowler 2"
    };

    public BallSimulatorService(
            JdbcTemplate jdbcTemplate,
            BallWebSocketHandler webSocketHandler,
            AiCommentaryService aiCommentaryService) {
        this.jdbcTemplate = jdbcTemplate;
        this.webSocketHandler = webSocketHandler;
        this.aiCommentaryService = aiCommentaryService;
    }

    private static class BattingState {

        private final String[] lineup;
        private int strikerIndex = 0;
        private int nonStrikerIndex = 1;
        private int nextBatterIndex = 2;
        private long legalBalls = 0;

        BattingState(String[] lineup) {
            this.lineup = lineup;
        }

        String getStriker() {
            return strikerIndex < lineup.length
                    ? lineup[strikerIndex] : "Tailender";
        }

        String getNonStriker() {
            return nonStrikerIndex < lineup.length
                    ? lineup[nonStrikerIndex] : "Tailender";
        }

        void applyDelivery(
                int totalRuns,
                boolean legalDelivery,
                boolean wicket) {

            if (totalRuns % 2 != 0) {
                swapStrike();
            }

            if (wicket && nextBatterIndex < lineup.length) {
                strikerIndex = nextBatterIndex++;
            }

            if (legalDelivery) {
                legalBalls++;

                if (legalBalls % 6 == 0) {
                    swapStrike();
                }
            }
        }

        private void swapStrike() {
            int temporary = strikerIndex;
            strikerIndex = nonStrikerIndex;
            nonStrikerIndex = temporary;
        }
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 3000)
    @Transactional
    public void generateBall() {

        List<String> activeMatches = jdbcTemplate.queryForList("""
            SELECT id
            FROM matches
            WHERE status = 'LIVE'
              AND simulation_enabled = TRUE
            ORDER BY created_at ASC
            """, String.class);

        for (String matchId : activeMatches) {
            processMatch(matchId);
        }
    }

    @Transactional
    public boolean generateBall(String matchId) {
        return processMatch(matchId);
    }

    private boolean processMatch(String matchId) {

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
            SELECT id, team1, team2, format, overs_per_innings,
                   current_innings, status, simulation_enabled
            FROM matches
            WHERE id = ?
            FOR UPDATE
            """, matchId);

        if (rows.isEmpty()) {
            return false;
        }

        Map<String, Object> match = rows.get(0);

        if (!"LIVE".equals(String.valueOf(match.get("status")))
                || !Boolean.TRUE.equals(match.get("simulation_enabled"))) {
            return false;
        }

        String format = String.valueOf(match.get("format")).toUpperCase();
        String team1 = String.valueOf(match.get("team1"));
        String team2 = String.valueOf(match.get("team2"));

        int innings = ((Number) match.get("current_innings")).intValue();
        int configuredOvers =
                ((Number) match.get("overs_per_innings")).intValue();

        int maxOvers = "TEST".equals(format)
                ? Math.min(configuredOvers, TEST_SIMULATION_OVERS)
                : configuredOvers;

        long maxLegalBalls = (long) maxOvers * 6;

        long legalCount = count("""
            SELECT COUNT(*) FROM balls
            WHERE match_id = ? AND innings = ?
              AND is_legal_delivery = TRUE
            """, matchId, innings);

        int wicketsBefore = (int) count("""
            SELECT COUNT(*) FROM balls
            WHERE match_id = ? AND innings = ?
              AND is_wicket = TRUE
            """, matchId, innings);

        long scoreBefore = count("""
            SELECT COALESCE(SUM(total_runs), 0) FROM balls
            WHERE match_id = ? AND innings = ?
            """, matchId, innings);

        if (legalCount >= maxLegalBalls || wicketsBefore >= MAX_WICKETS) {
            finishInnings(matchId, innings, format, team1, team2);
            return true;
        }

        int overNumber = (int) (legalCount / 6);
        int ballNumber = (int) (legalCount % 6) + 1;

        jdbcTemplate.update("""
            INSERT INTO match_overs (
                match_id, innings, over_number, status
            )
            VALUES (?, ?, ?, 'OPEN')
            ON CONFLICT (match_id, innings, over_number) DO NOTHING
            """, matchId, innings, overNumber);

        BattingState battingState = getBattingState(
                matchId, innings, team1, team2
        );

        String batsman = battingState.getStriker();

        boolean team1Batting = innings % 2 == 1;
        String bowlingTeam = team1Batting ? team2 : team1;

        String[] bowlers = lineupForBowlers(bowlingTeam);
        String bowler = bowlers[overNumber % bowlers.length];

        ThreadLocalRandom random = ThreadLocalRandom.current();

        double requiredRate = getRequiredRunRate(
                matchId, format, innings, scoreBefore, maxLegalBalls, legalCount
        );

        int batterRuns = generateRuns(
                format, overNumber, requiredRate, random
        );

        int extras = 0;
        String extraType = null;
        boolean legalDelivery = true;

        double extraChance = random.nextDouble();

        if (extraChance < 0.035) {
            batterRuns = 0;
            extras = 1;
            extraType = "WIDE";
            legalDelivery = false;

        } else if (extraChance < 0.055) {
            extras = 1;
            extraType = "NO_BALL";
            legalDelivery = false;

        } else if (extraChance < 0.065) {
            batterRuns = 0;
            extras = random.nextInt(1, 3);
            extraType = "BYE";
        }

        double wicketProbability = switch (format) {
            case "T20" -> 0.035;
            case "ODI" -> 0.027;
            case "TEST" -> 0.022;
            default -> 0.03;
        };

        if (requiredRate > 10) {
            wicketProbability += 0.012;
        }

        boolean wicket = legalDelivery
                && random.nextDouble() < wicketProbability;

        if (wicket) {
            batterRuns = 0;
        }

        int totalRuns = batterRuns + extras;
        String wicketType = wicket ? "BOWLED" : null;

        long sequence = count("""
            SELECT COALESCE(MAX(seq), 0) + 1
            FROM balls WHERE match_id = ?
            """, matchId);

        jdbcTemplate.update("""
            INSERT INTO balls (
                match_id, innings, seq, over_number, ball_number,
                batsman, bowler, batter_runs, extras, total_runs,
                extra_type, is_legal_delivery, is_wicket, wicket_type
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            matchId, innings, sequence, overNumber, ballNumber,
            batsman, bowler, batterRuns, extras, totalRuns,
            extraType, legalDelivery, wicket, wicketType
        );

        battingState.applyDelivery(totalRuns, legalDelivery, wicket);

        long legalAfter = legalCount + (legalDelivery ? 1 : 0);
        int wicketsAfter = wicketsBefore + (wicket ? 1 : 0);
        long scoreAfter = scoreBefore + totalRuns;

        boolean targetReached = false;

        if (!"demo".equals(matchId) && ("T20".equals(format) || "ODI".equals(format))
                && innings == 2) {

            long target = inningsScore(matchId, 1) + 1;
            targetReached = scoreAfter >= target;

        } else if ("TEST".equals(format) && innings == 4) {

            long target = inningsScore(matchId, 1)
                    + inningsScore(matchId, 3)
                    - inningsScore(matchId, 2) + 1;

            targetReached = scoreAfter >= target;
        }

        boolean inningsEnded = legalAfter >= maxLegalBalls
                || wicketsAfter >= MAX_WICKETS
                || targetReached;

        boolean overEnded = legalDelivery && legalAfter % 6 == 0;

        if (overEnded || inningsEnded) {

            long overRuns = count("""
                SELECT COALESCE(SUM(total_runs), 0)
                FROM balls
                WHERE match_id = ? AND innings = ? AND over_number = ?
                """, matchId, innings, overNumber);

            jdbcTemplate.update("""
                UPDATE match_overs
                SET status = 'COMPLETED', result_bucket = ?
                WHERE match_id = ? AND innings = ? AND over_number = ?
                """, getBucket(overRuns), matchId, innings, overNumber);
        }

        if (inningsEnded) {
            finishInnings(matchId, innings, format, team1, team2);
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
            """, matchId, sequence);

        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    webSocketHandler.broadcast(matchId, savedBall);
                    aiCommentaryService.generateCommentary(matchId, savedBall);
                }
            }
        );

        System.out.println(
            "Match " + matchId
            + " | " + format
            + " | Innings " + innings
            + " | " + overNumber + "." + ballNumber
            + " | " + scoreAfter + "/" + wicketsAfter
            + " | " + batsman + " vs " + bowler
            + " | Runs: " + totalRuns
            + (wicket ? " | WICKET" : "")
            + (!legalDelivery ? " | " + extraType : "")
        );

        return true;
    }

    public Map<String, String> getBattingPair(
            String matchId, int innings, String team1, String team2) {

        BattingState state = getBattingState(
                matchId, innings, team1, team2
        );

        return Map.of(
                "striker", state.getStriker(),
                "nonStriker", state.getNonStriker()
        );
    }

    private BattingState getBattingState(
            String matchId, int innings, String team1, String team2) {

        String key = matchId + ":" + innings;

        return inningsStates.computeIfAbsent(key, ignored -> {

            boolean team1Batting = innings % 2 == 1;
            String battingTeam = team1Batting ? team1 : team2;

            BattingState state = new BattingState(
                    lineupForBatters(battingTeam)
            );

            List<Map<String, Object>> previousBalls =
                    jdbcTemplate.queryForList("""
                        SELECT total_runs, is_legal_delivery, is_wicket
                        FROM balls
                        WHERE match_id = ? AND innings = ?
                        ORDER BY seq ASC
                        """, matchId, innings);

            for (Map<String, Object> ball : previousBalls) {
                state.applyDelivery(
                    ((Number) ball.get("total_runs")).intValue(),
                    Boolean.TRUE.equals(ball.get("is_legal_delivery")),
                    Boolean.TRUE.equals(ball.get("is_wicket"))
                );
            }

            return state;
        });
    }

    private String[] lineupForBatters(String team) {
        if ("India".equalsIgnoreCase(team)) return INDIA_BATTERS;
        if ("Australia".equalsIgnoreCase(team)) return AUSTRALIA_BATTERS;
        return GENERIC_BATTERS;
    }

    private String[] lineupForBowlers(String team) {
        if ("India".equalsIgnoreCase(team)) return INDIA_BOWLERS;
        if ("Australia".equalsIgnoreCase(team)) return AUSTRALIA_BOWLERS;
        return GENERIC_BOWLERS;
    }

    private int generateRuns(
            String format, int over, double requiredRate,
            ThreadLocalRandom random) {

        int[] weights;

        switch (format) {
            case "T20" -> {
                if (over >= 15) {
                    weights = new int[]{22, 32, 10, 1, 22, 13};
                } else if (over <= 5) {
                    weights = new int[]{25, 35, 10, 1, 18, 11};
                } else {
                    weights = new int[]{28, 35, 10, 1, 17, 9};
                }
            }
            case "ODI" -> {
                if (over >= 40) {
                    weights = new int[]{28, 38, 11, 1, 16, 6};
                } else if (over <= 9) {
                    weights = new int[]{31, 40, 11, 1, 13, 4};
                } else {
                    weights = new int[]{36, 39, 10, 1, 11, 3};
                }
            }
            default -> weights = new int[]{52, 32, 8, 1, 6, 1};
        }

        if (requiredRate > 10) {
            weights[0] = Math.max(5, weights[0] - 8);
            weights[4] += 4;
            weights[5] += 4;
        } else if (requiredRate > 7) {
            weights[0] = Math.max(5, weights[0] - 4);
            weights[4] += 2;
            weights[5] += 2;
        }

        int total = 0;
        for (int weight : weights) total += weight;

        int choice = random.nextInt(total);
        int[] runs = {0, 1, 2, 3, 4, 6};

        for (int i = 0; i < weights.length; i++) {
            choice -= weights[i];
            if (choice < 0) return runs[i];
        }

        return 0;
    }

    private double getRequiredRunRate(
            String matchId, String format, int innings,
            long currentScore, long maxBalls, long legalBalls) {

        if ("demo".equals(matchId)) return 0;

        boolean chasing = ("T20".equals(format) || "ODI".equals(format))
                && innings == 2 || "TEST".equals(format) && innings == 4;

        if (!chasing) return 0;

        long target;

        if ("TEST".equals(format)) {
            target = inningsScore(matchId, 1)
                    + inningsScore(matchId, 3)
                    - inningsScore(matchId, 2) + 1;
        } else {
            target = inningsScore(matchId, 1) + 1;
        }

        long remainingRuns = Math.max(0, target - currentScore);
        long remainingBalls = Math.max(1, maxBalls - legalBalls);

        return remainingRuns * 6.0 / remainingBalls;
    }

    private void finishInnings(
            String matchId, int innings, String format,
            String team1, String team2) {

        jdbcTemplate.update("""
            UPDATE match_overs
            SET status = 'COMPLETED',
                result_bucket = COALESCE(result_bucket, '0-5')
            WHERE match_id = ? AND innings = ? AND status <> 'COMPLETED'
            """, matchId, innings);

        inningsStates.remove(matchId + ":" + innings);

        if ("demo".equals(matchId)) {
            startNextInnings(matchId, innings + 1);
            return;
        }

        if (!"TEST".equals(format)) {

            if (innings == 1) {
                startNextInnings(matchId, 2);
                return;
            }

            long first = inningsScore(matchId, 1);
            long second = inningsScore(matchId, 2);

            if (second > first) {
                completeMatch(matchId,
                        team2 + " won by " + (10 - wickets(matchId, 2))
                                + " wickets", team2);
            } else if (second < first) {
                completeMatch(matchId,
                        team1 + " won by " + (first - second) + " runs",
                        team1);
            } else {
                completeMatch(matchId, "Match tied", null);
            }

            return;
        }

        if (innings < 3) {
            startNextInnings(matchId, innings + 1);
            return;
        }

        if (innings == 3) {

            long team1Total = inningsScore(matchId, 1)
                    + inningsScore(matchId, 3);
            long team2Total = inningsScore(matchId, 2);

            if (team1Total < team2Total) {
                completeMatch(matchId,
                        team2 + " won by an innings and "
                                + (team2Total - team1Total) + " runs",
                        team2);
            } else {
                startNextInnings(matchId, 4);
            }

            return;
        }

        long team1Total = inningsScore(matchId, 1)
                + inningsScore(matchId, 3);
        long team2First = inningsScore(matchId, 2);
        long team2Second = inningsScore(matchId, 4);

        long target = team1Total - team2First + 1;

        if (team2Second >= target) {
            completeMatch(matchId,
                    team2 + " won by " + (10 - wickets(matchId, 4))
                            + " wickets", team2);
        } else if (wickets(matchId, 4) >= MAX_WICKETS) {
            completeMatch(matchId,
                    team1 + " won by " + (target - team2Second - 1)
                            + " runs", team1);
        } else {
            completeMatch(matchId, "Test match drawn", null);
        }
    }

    private void startNextInnings(String matchId, int innings) {

        jdbcTemplate.update("""
            UPDATE matches
            SET current_innings = ?
            WHERE id = ? AND status = 'LIVE'
            """, innings, matchId);

        jdbcTemplate.update("""
            INSERT INTO match_overs (match_id, innings, over_number, status)
            VALUES (?, ?, 0, 'OPEN')
            ON CONFLICT (match_id, innings, over_number) DO NOTHING
            """, matchId, innings);

        System.out.println(
                "Match " + matchId + " starting innings " + innings
        );
    }

    private void completeMatch(
            String matchId, String result, String winner) {

        jdbcTemplate.update("""
            UPDATE matches
            SET status = 'COMPLETED',
                simulation_enabled = FALSE,
                completed_at = CURRENT_TIMESTAMP,
                result = ?,
                winner = ?
            WHERE id = ?
            """, result, winner, matchId);

        inningsStates.keySet().removeIf(key ->
                key.startsWith(matchId + ":"));

        System.out.println(
                "MATCH COMPLETED: " + matchId + " | " + result
        );
    }

    private long inningsScore(String matchId, int innings) {
        return count("""
            SELECT COALESCE(SUM(total_runs), 0)
            FROM balls WHERE match_id = ? AND innings = ?
            """, matchId, innings);
    }

    private int wickets(String matchId, int innings) {
        return (int) count("""
            SELECT COUNT(*) FROM balls
            WHERE match_id = ? AND innings = ? AND is_wicket = TRUE
            """, matchId, innings);
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private String getBucket(long runs) {
        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";
        return "11+";
    }
}
