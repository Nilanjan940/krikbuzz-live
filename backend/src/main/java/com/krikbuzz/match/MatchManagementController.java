package com.krikbuzz.match;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/matches")
public class MatchManagementController {

    private final JdbcTemplate jdbcTemplate;

    public MatchManagementController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createMatch(@RequestBody Map<String, Object> request) {

        String team1 = requiredText(request, "team1", 100);
        String team2 = requiredText(request, "team2", 100);

        if (team1.equalsIgnoreCase(team2)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "The two teams must be different."
            );
        }

        String format = requiredText(request, "format", 10).toUpperCase();

        int overs = switch (format) {
            case "T20" -> 20;
            case "ODI" -> 50;
            case "TEST" -> 90;
            default -> throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Format must be T20, ODI or TEST."
            );
        };

        String series = optionalText(request, "seriesName", 150);
        String venue = optionalText(request, "venue", 200);
        Timestamp scheduledAt = parseScheduledAt(request.get("scheduledAt"));

        String id = UUID.randomUUID().toString();

        jdbcTemplate.update("""
            INSERT INTO matches (
                id, team1, team2, status, current_innings,
                format, overs_per_innings, series_name, venue,
                scheduled_at, created_at, simulation_enabled
            )
            VALUES (
                ?, ?, ?, 'SCHEDULED', 1,
                ?, ?, ?, ?, ?, NOW(), FALSE
            )
            """,
            id, team1, team2, format, overs,
            series, venue, scheduledAt
        );

        return getMatch(id);
    }

    @PostMapping("/{matchId}/start")
    public Map<String, Object> startMatch(@PathVariable String matchId) {

        int updated = jdbcTemplate.update("""
            UPDATE matches
            SET status = 'LIVE',
                started_at = NOW(),
                simulation_enabled = TRUE
            WHERE id = ?
              AND status = 'SCHEDULED'
            """, matchId);

        if (updated == 0) {
            ensureMatchExists(matchId);
            throw new ResponseStatusException(
                HttpStatus.CONFLICT, "Only scheduled matches can be started."
            );
        }

        return getMatch(matchId);
    }

    @PostMapping("/{matchId}/abandon")
    public Map<String, Object> abandonMatch(@PathVariable String matchId) {

        int updated = jdbcTemplate.update("""
            UPDATE matches
            SET status = 'ABANDONED',
                simulation_enabled = FALSE,
                completed_at = NOW(),
                result = 'Match abandoned',
                winner = NULL
            WHERE id = ?
              AND status IN ('SCHEDULED', 'LIVE')
            """, matchId);

        if (updated == 0) {
            ensureMatchExists(matchId);
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Only scheduled or live matches can be abandoned."
            );
        }

        return getMatch(matchId);
    }

    private String requiredText(
            Map<String, Object> request, String key, int maxLength) {

        Object value = request.get(key);

        if (value == null || value.toString().isBlank()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, key + " is required."
            );
        }

        String result = value.toString().trim();

        if (result.length() > maxLength) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                key + " cannot exceed " + maxLength + " characters."
            );
        }

        return result;
    }

    private String optionalText(
            Map<String, Object> request, String key, int maxLength) {

        Object value = request.get(key);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        String result = value.toString().trim();

        if (result.length() > maxLength) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                key + " cannot exceed " + maxLength + " characters."
            );
        }

        return result;
    }

    private Timestamp parseScheduledAt(Object value) {

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        try {
            return Timestamp.from(
                OffsetDateTime.parse(value.toString()).toInstant()
            );
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "scheduledAt must be an ISO-8601 timestamp with timezone."
            );
        }
    }

    private Map<String, Object> getMatch(String id) {
        return jdbcTemplate.queryForMap("""
            SELECT id, team1, team2, status, current_innings,
                   format, overs_per_innings, series_name, venue,
                   scheduled_at, created_at, started_at, completed_at,
                   result, winner, simulation_enabled
            FROM matches
            WHERE id = ?
            """, id);
    }

    private void ensureMatchExists(String id) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM matches WHERE id = ?",
            Integer.class,
            id
        );

        if (count == null || count == 0) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Match not found."
            );
        }
    }
}