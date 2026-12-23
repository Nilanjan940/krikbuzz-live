package com.krikbuzz.ai;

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
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/matches")
public class AskMatchController {

    private final JdbcTemplate jdbcTemplate;
    private final OllamaService ollamaService;

    public AskMatchController(
            JdbcTemplate jdbcTemplate,
            OllamaService ollamaService) {
        this.jdbcTemplate = jdbcTemplate;
        this.ollamaService = ollamaService;
    }

    public record AskRequest(
        @NotBlank @Size(max = 300) String question
    ) {}

    @PostMapping("/{matchId}/ask")
    public ResponseEntity<Map<String, String>> ask(
            @PathVariable String matchId,
            @Valid @RequestBody AskRequest request) {

        Integer innings;

        try {
            innings = jdbcTemplate.queryForObject("""
                SELECT current_innings
                FROM matches
                WHERE id = ?
                """, Integer.class, matchId);
        } catch (Exception ex) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Match not found"
            );
        }

        if (innings == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Match not found"
            );
        }

        String question = request.question().trim();
        String intent = classifyQuestion(question);

        if ("UNSUPPORTED".equals(intent)) {
            return response(
                "I can answer questions about the current innings score, "
                + "wickets, overs and run rate. I don't have verified data "
                + "to answer that question."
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

            default ->
                "I don't have verified data to answer that question.";
        };

        return response(answer);
    }

    private String classifyQuestion(String question) {
        return fallbackIntent(question);
    }
    private String fallbackIntent(String question) {
        String q = question.toLowerCase(Locale.ROOT);

        if (q.contains("run rate") || q.contains("scoring rate")) {
            return "RUN_RATE";
        }

        if (q.matches(".*\\b(wicket|wickets)\\b.*")) {
            return "WICKETS";
        }

        if (q.matches(".*\\b(over|overs|balls bowled)\\b.*")) {
            return "OVERS";
        }

        if (q.matches(".*\\b(score|runs|total)\\b.*")) {
            return "SCORE";
        }

        return "UNSUPPORTED";
    }

    private ResponseEntity<Map<String, String>> response(String answer) {
        return ResponseEntity.ok(Map.of("answer", answer));
    }
}