package com.krikbuzz.match;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final JdbcTemplate jdbcTemplate;

    public MatchController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
}