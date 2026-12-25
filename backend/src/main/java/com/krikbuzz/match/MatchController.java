package com.krikbuzz.match;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.krikbuzz.simulator.BallSimulatorService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final JdbcTemplate jdbcTemplate;
    private final BallSimulatorService ballSimulatorService;

    public MatchController(
            JdbcTemplate jdbcTemplate,
            BallSimulatorService ballSimulatorService) {
        this.jdbcTemplate = jdbcTemplate;
        this.ballSimulatorService = ballSimulatorService;
    }

    @GetMapping
    public List<Map<String, Object>> getMatches() {
        return jdbcTemplate.queryForList("""
            SELECT id, team1, team2, status, current_innings, created_at, started_at
            FROM matches
            ORDER BY created_at DESC
            """);
    }

    @GetMapping("/{matchId}/balls")
    public Map<String, Object> getBalls(
            @PathVariable String matchId,
            @RequestParam(defaultValue = "0") long since) {

        ensureMatchExists(matchId);

        List<Map<String, Object>> balls = jdbcTemplate.queryForList("""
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
            WHERE match_id = ? AND seq > ?
            ORDER BY seq ASC
            """, matchId, since);

        return Map.of("balls", balls);
    }

    @GetMapping("/{matchId}/scorecard")
    public Map<String, Object> getScorecard(@PathVariable String matchId) {

        ensureMatchExists(matchId);

        Map<String, Object> match = jdbcTemplate.queryForMap("""
            SELECT team1, team2, current_innings
            FROM matches
            WHERE id = ?
            """, matchId);

        List<Map<String, Object>> deliveries = jdbcTemplate.queryForList("""
            SELECT innings, seq, over_number, ball_number,
                   batsman, bowler, batter_runs, extras, total_runs,
                   extra_type, is_legal_delivery, is_wicket, wicket_type
            FROM balls
            WHERE match_id = ?
            ORDER BY innings ASC, seq ASC
            """, matchId);

        Map<Integer, InningsScore> inningsMap = new LinkedHashMap<>();

        for (Map<String, Object> ball : deliveries) {

            int inningsNumber = number(ball.get("innings")).intValue();

            InningsScore innings = inningsMap.computeIfAbsent(
                inningsNumber, key -> new InningsScore(key)
            );

            String batsman = (String) ball.get("batsman");
            String bowler = (String) ball.get("bowler");
            String extraType = (String) ball.get("extra_type");
            String wicketType = (String) ball.get("wicket_type");

            int batterRuns = number(ball.get("batter_runs")).intValue();
            int extras = number(ball.get("extras")).intValue();
            int totalRuns = number(ball.get("total_runs")).intValue();

            boolean legal = Boolean.TRUE.equals(ball.get("is_legal_delivery"));
            boolean wicket = Boolean.TRUE.equals(ball.get("is_wicket"));

            innings.runs += totalRuns;
            innings.extras += extras;

            if (wicket) {
                innings.wickets++;
            }

            BattingLine batting = innings.batting.computeIfAbsent(
                batsman, BattingLine::new
            );

            batting.runs += batterRuns;
            batting.fours += batterRuns == 4 ? 1 : 0;
            batting.sixes += batterRuns == 6 ? 1 : 0;

            if (!"WIDE".equalsIgnoreCase(extraType)) {
                batting.ballsFaced++;
            }

            BowlingLine bowling = innings.bowling.computeIfAbsent(
                bowler, BowlingLine::new
            );

            if (legal) {
                bowling.legalBalls++;
                innings.legalBalls++;
            }

            // Byes and leg-byes are not charged to the bowler.
            if ("BYE".equalsIgnoreCase(extraType)
                    || "LEG_BYE".equalsIgnoreCase(extraType)) {
                bowling.runsConceded += batterRuns;
            } else {
                bowling.runsConceded += totalRuns;
            }

            if (wicket && isBowlerCreditedWicket(wicketType)) {
                bowling.wickets++;
            }

            int overNumber = number(ball.get("over_number")).intValue();

            OverLine over = innings.overs.computeIfAbsent(
                overNumber, OverLine::new
            );

            over.runs += totalRuns;

            if (legal) {
                over.legalBalls++;
            }

            if (wicket) {
                over.wickets++;
            }
        }

        List<Map<String, Object>> scorecards = new ArrayList<>();

        for (InningsScore innings : inningsMap.values()) {
            scorecards.add(innings.toMap());
        }

        int currentInnings = number(match.get("current_innings")).intValue();

        Map<String, String> batters = ballSimulatorService.getBattingPair(
            matchId,
            currentInnings,
            (String) match.get("team1"),
            (String) match.get("team2")
        );

        return Map.of(
            "matchId", matchId,
            "innings", scorecards,
            "batters", batters
        );
    }

    private void ensureMatchExists(String matchId) {
        Integer matchExists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM matches WHERE id = ?",
            Integer.class,
            matchId
        );

        if (matchExists == null || matchExists == 0) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Match not found"
            );
        }
    }

    private static Number number(Object value) {
        return value instanceof Number n ? n : 0;
    }

    private static boolean isBowlerCreditedWicket(String wicketType) {
        if (wicketType == null) {
            return true;
        }

        return switch (wicketType.toUpperCase()) {
            case "RUN_OUT",
                 "RETIRED_HURT",
                 "OBSTRUCTING_THE_FIELD",
                 "RETIRED_OUT" -> false;
            default -> true;
        };
    }

    private static String overs(long legalBalls) {
        return (legalBalls / 6) + "." + (legalBalls % 6);
    }

    private static class InningsScore {

        final int innings;
        int runs;
        int wickets;
        int extras;
        long legalBalls;

        final Map<String, BattingLine> batting = new LinkedHashMap<>();
        final Map<String, BowlingLine> bowling = new LinkedHashMap<>();
        final Map<Integer, OverLine> overs = new LinkedHashMap<>();

        InningsScore(int innings) {
            this.innings = innings;
        }

        Map<String, Object> toMap() {

            List<Map<String, Object>> battingRows = batting.values()
                .stream().map(BattingLine::toMap).toList();

            List<Map<String, Object>> bowlingRows = bowling.values()
                .stream().map(BowlingLine::toMap).toList();

            List<Map<String, Object>> overRows = overs.values()
                .stream().map(OverLine::toMap).toList();

            double runRate = legalBalls == 0
                ? 0.0
                : Math.round((runs * 6.0 / legalBalls) * 100.0) / 100.0;

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("innings", innings);
            result.put("runs", runs);
            result.put("wickets", wickets);
            result.put("overs", overs(legalBalls));
            result.put("legalBalls", legalBalls);
            result.put("runRate", runRate);
            result.put("extras", extras);
            result.put("batting", battingRows);
            result.put("bowling", bowlingRows);
            result.put("overHistory", overRows);

            return result;
        }
    }

    private static class BattingLine {

        final String name;
        int runs;
        int ballsFaced;
        int fours;
        int sixes;

        BattingLine(String name) {
            this.name = name;
        }

        Map<String, Object> toMap() {
            double strikeRate = ballsFaced == 0
                ? 0.0
                : Math.round((runs * 100.0 / ballsFaced) * 100.0) / 100.0;

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("batter", name);
            result.put("runs", runs);
            result.put("balls", ballsFaced);
            result.put("fours", fours);
            result.put("sixes", sixes);
            result.put("strikeRate", strikeRate);

            return result;
        }
    }

    private static class BowlingLine {

        final String name;
        int runsConceded;
        int wickets;
        long legalBalls;

        BowlingLine(String name) {
            this.name = name;
        }

        Map<String, Object> toMap() {
            double economy = legalBalls == 0
                ? 0.0
                : Math.round((runsConceded * 6.0 / legalBalls) * 100.0) / 100.0;

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("bowler", name);
            result.put("overs", overs(legalBalls));
            result.put("legalBalls", legalBalls);
            result.put("runs", runsConceded);
            result.put("wickets", wickets);
            result.put("economy", economy);

            return result;
        }
    }

    private static class OverLine {

        final int over;
        int runs;
        int wickets;
        long legalBalls;

        OverLine(int over) {
            this.over = over;
        }

        Map<String, Object> toMap() {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("over", over);
            result.put("runs", runs);
            result.put("wickets", wickets);
            result.put("legalBalls", legalBalls);
            result.put("overs", overs(legalBalls));

            return result;
        }
    }
}
