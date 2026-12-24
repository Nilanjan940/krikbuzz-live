package com.krikbuzz.match;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchHistoryController {

    private final JdbcTemplate jdbcTemplate;

    public MatchHistoryController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/history")
    public List<Map<String, Object>> getMatchHistory(
            @RequestParam(required = false) String format,
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String series,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {

        StringBuilder sql = new StringBuilder("""
            SELECT id, team1, team2, status, current_innings,
                   format, overs_per_innings, series_name, venue,
                   scheduled_at, created_at, started_at, completed_at,
                   result, winner, simulation_enabled
            FROM matches
            WHERE 1 = 1
            """);

        List<Object> params = new ArrayList<>();

        if (format != null && !format.isBlank()) {
            sql.append(" AND format = ?");
            params.add(format.trim().toUpperCase());
        }

        if (team != null && !team.isBlank()) {
            sql.append("""
                 AND (
                    team1 ILIKE ?
                    OR team2 ILIKE ?
                 )
                """);
            String pattern = "%" + team.trim() + "%";
            params.add(pattern);
            params.add(pattern);
        }

        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            params.add(status.trim().toUpperCase());
        }

        if (series != null && !series.isBlank()) {
            sql.append(" AND series_name ILIKE ?");
            params.add("%" + series.trim() + "%");
        }

        if (from != null && !from.isBlank()) {
            sql.append(" AND COALESCE(scheduled_at, created_at)::date >= CAST(? AS date)");
            params.add(from.trim());
        }

        if (to != null && !to.isBlank()) {
            sql.append(" AND COALESCE(scheduled_at, created_at)::date <= CAST(? AS date)");
            params.add(to.trim());
        }

        sql.append(" ORDER BY COALESCE(scheduled_at, created_at) DESC");

        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }
}
