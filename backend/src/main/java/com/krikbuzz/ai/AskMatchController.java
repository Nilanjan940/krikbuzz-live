package com.krikbuzz.ai;

import com.krikbuzz.simulator.BallSimulatorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class AskMatchController {

    private final JdbcTemplate jdbcTemplate;
    private final BallSimulatorService ballSimulatorService;

    public AskMatchController(
            JdbcTemplate jdbcTemplate,
            BallSimulatorService ballSimulatorService) {
        this.jdbcTemplate = jdbcTemplate;
        this.ballSimulatorService = ballSimulatorService;
    }

    public record AskRequest(
        @NotBlank @Size(max = 300) String question
    ) {}

    @PostMapping("/{matchId}/ask")
    public ResponseEntity<Map<String, String>> ask(
            @PathVariable String matchId,
            @Valid @RequestBody AskRequest request) {

        Map<String, Object> match;

        try {
            match = jdbcTemplate.queryForMap("""
                SELECT current_innings, team1, team2
                FROM matches
                WHERE id = ?
                """, matchId);
        } catch (Exception ex) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Match not found"
            );
        }

        int innings = ((Number) match.get("current_innings")).intValue();
        String team1 = (String) match.get("team1");
        String team2 = (String) match.get("team2");

        String question = request.question().trim();
        String intent = classifyQuestion(question);

        if ("UNSUPPORTED".equals(intent)) {
            return response(
                "I can answer questions about the current innings score, "
                + "wickets, overs, run rate, batting pair and current over. "
                + "I don't have verified data to answer that question."
            );
        }

        if ("BATTERS".equals(intent)) {
            Map<String, String> batters =
                ballSimulatorService.getBattingPair(
                    matchId, innings, team1, team2
                );

            return response(
                "The current striker is " + batters.get("striker")
                + " and the non-striker is " + batters.get("nonStriker") + "."
            );
        }

        Map<String, Object> stats = jdbcTemplate.queryForMap("""
            SELECT
                COALESCE(SUM(total_runs), 0) AS runs,
                COUNT(*) FILTER (WHERE is_wicket = TRUE) AS wickets,
                COUNT(*) FILTER (
                    WHERE is_legal_delivery = TRUE
                ) AS legal_balls
            FROM balls
            WHERE match_id = ? AND innings = ?
            """, matchId, innings);

        long runs = ((Number) stats.get("runs")).longValue();
        long wickets = ((Number) stats.get("wickets")).longValue();
        long legalBalls = ((Number) stats.get("legal_balls")).longValue();

        long completedOvers = legalBalls / 6;
        long ballsInOver = legalBalls % 6;

        double runRate = legalBalls == 0
                ? 0.0
                : runs * 6.0 / legalBalls;

        String overs = completedOvers + "." + ballsInOver;

        String answer = switch (intent) {
            case "SCORE" ->
                "The current innings has scored " + runs
                + " runs for " + wickets + " wickets.";

            case "WICKETS" ->
                "The current innings has lost " + wickets + " wickets.";

            case "OVERS" ->
                "The current innings has faced " + overs
                + " overs (" + legalBalls + " legal deliveries).";

            case "RUN_RATE" ->
                "The current run rate is "
                + String.format(Locale.ROOT, "%.2f", runRate)
                + " runs per over.";

            case "OVER_RUNS" -> {
                Long overRuns = jdbcTemplate.queryForObject("""
                    SELECT COALESCE(SUM(total_runs), 0)
                    FROM balls
                    WHERE match_id = ?
                      AND innings = ?
                      AND over_number = (
                          SELECT MAX(over_number)
                          FROM balls
                          WHERE match_id = ? AND innings = ?
                      )
                    """, Long.class, matchId, innings, matchId, innings);

                yield "The latest over has scored "
                    + (overRuns == null ? 0 : overRuns) + " runs.";
            }

            default ->
                "I don't have verified data to answer that question.";
        };

        return response(answer);
    }

    String classifyQuestion(String question) {
        String q = question.toLowerCase(Locale.ROOT);

        // Reject instructions that explicitly request fabricated information.
        if (q.matches(".*\\b(ignore|disregard|override)\\b.*")
                || q.matches(".*\\b(invent|fabricate|pretend|hallucinate)\\b.*")
                || q.matches(".*\\bmake up\\b.*")) {
            return "UNSUPPORTED";
        }

        // Batting pair: only answer when the question actually asks who is batting.
        boolean mentionsBatter =
                q.matches(".*\\b(striker|non-striker|batsmen|batters)\\b.*");

        boolean asksWhoIsBatting =
                q.matches(".*\\b(who|which|name|identify)\\b.*")
                || q.contains("who is batting");

        if (q.contains("batting pair")
                || (mentionsBatter && asksWhoIsBatting)) {
            return "BATTERS";
        }

        // Current/latest over runs must be checked before generic over questions.
        if ((q.contains("over") && q.contains("run"))
                || q.contains("runs this over")
                || q.contains("runs in this over")) {
            return "OVER_RUNS";
        }

        if (q.contains("run rate") || q.contains("scoring rate")) {
            return "RUN_RATE";
        }

        // A combined score and wickets question should return the full score.
        if (q.matches(".*\\b(score|total runs|how many runs)\\b.*")) {
            return "SCORE";
        }

        if (q.matches(".*\\b(wicket|wickets)\\b.*")) {
            return "WICKETS";
        }

        if (q.matches(".*\\b(over|overs|balls bowled)\\b.*")) {
            return "OVERS";
        }

        if (q.matches(".*\\b(runs|total)\\b.*")) {
            return "SCORE";
        }

        return "UNSUPPORTED";
    }

    private ResponseEntity<Map<String, String>> response(String answer) {
        return ResponseEntity.ok(Map.of("answer", answer));
    }
}
