package com.krikbuzz.prediction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class PredictionController {

    private final JdbcTemplate jdbcTemplate;

    public PredictionController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record PredictionRequest(
        @NotNull @Min(1) Integer innings,
        @NotNull @Min(0) Integer over,
        @NotBlank
        @Pattern(regexp = "^(0-5|6-10|11\\+)$")
        String bucket
    ) {}

    @PostMapping("/{matchId}/predictions")
    @Transactional
    public ResponseEntity<?> submitPrediction(
            @PathVariable String matchId,
            @Valid @RequestBody PredictionRequest request,
            Authentication authentication) {

        boolean isFan = authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_FAN"));

        if (!isFan) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", "Only FAN accounts can submit predictions."));
        }

        List<String> matchRows = jdbcTemplate.query(
            "SELECT id FROM matches WHERE id = ?",
            (rs, rowNum) -> rs.getString("id"),
            matchId
        );

        if (matchRows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        List<String> statuses = jdbcTemplate.query("""
            SELECT status
            FROM match_overs
            WHERE match_id = ?
              AND innings = ?
              AND over_number = ?
            FOR UPDATE
            """,
            (rs, rowNum) -> rs.getString("status"),
            matchId, request.innings(), request.over()
        );

        if (statuses.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "This over is not available for predictions."));
        }

        if (!"OPEN".equals(statuses.get(0))) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Predictions for this over are locked."));
        }

        Long userId = jdbcTemplate.queryForObject(
            "SELECT id FROM users WHERE email = ?",
            Long.class,
            authentication.getName()
        );

        try {
            jdbcTemplate.update("""
                INSERT INTO predictions (
                    user_id, match_id, innings, over_number, bucket
                )
                VALUES (?, ?, ?, ?, ?)
                """,
                userId,
                matchId,
                request.innings(),
                request.over(),
                request.bucket()
            );

            return ResponseEntity.status(HttpStatus.CREATED).body(
                Map.of(
                    "message", "Prediction submitted successfully.",
                    "matchId", matchId,
                    "innings", request.innings(),
                    "over", request.over(),
                    "bucket", request.bucket()
                )
            );

        } catch (DuplicateKeyException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "You have already predicted this over."));
        }
    }

    @GetMapping("/{matchId}/predictions/mine")
public ResponseEntity<?> getMyPredictions(
        @PathVariable String matchId,
        Authentication authentication) {

    if (authentication == null
            || !authentication.isAuthenticated()
            || "anonymousUser".equals(authentication.getName())) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(Map.of("error", "Please log in to view your predictions."));
    }

    List<Map<String, Object>> predictions = jdbcTemplate.queryForList("""
        SELECT
            p.id,
            p.innings,
            p.over_number AS "over",
            p.bucket AS "predictedBucket",
            mo.status AS "overStatus",
            mo.result_bucket AS "actualBucket",
            COALESCE(SUM(b.total_runs), 0) AS "actualRuns",
            p.points,
            p.created_at AS "createdAt"
        FROM predictions p
        JOIN users u ON u.id = p.user_id
        JOIN match_overs mo
          ON mo.match_id = p.match_id
         AND mo.innings = p.innings
         AND mo.over_number = p.over_number
        LEFT JOIN balls b
          ON b.match_id = p.match_id
         AND b.innings = p.innings
         AND b.over_number = p.over_number
        WHERE p.match_id = ?
          AND u.email = ?
        GROUP BY p.id, mo.status, mo.result_bucket
        ORDER BY p.innings DESC, p.over_number DESC
        """, matchId, authentication.getName());

    return ResponseEntity.ok(
        Map.of("predictions", predictions)
    );
}
    @GetMapping("/{matchId}/leaderboard")
    public ResponseEntity<?> getLeaderboard(@PathVariable String matchId) {

        List<String> matchRows = jdbcTemplate.query(
            "SELECT id FROM matches WHERE id = ?",
            (rs, rowNum) -> rs.getString("id"),
            matchId
        );

        if (matchRows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        List<Map<String, Object>> leaderboard = jdbcTemplate.queryForList("""
            SELECT
                ROW_NUMBER() OVER (
                    ORDER BY COALESCE(SUM(p.points), 0) DESC, u.name ASC
                ) AS rank,
                u.id AS "userId",
                u.name,
                COALESCE(SUM(p.points), 0) AS points,
                COUNT(p.id) AS predictions
            FROM users u
            LEFT JOIN predictions p
                ON p.user_id = u.id
               AND p.match_id = ?
            WHERE u.role = 'FAN'
            GROUP BY u.id, u.name
            ORDER BY points DESC, u.name ASC
            """, matchId);

        return ResponseEntity.ok(
            Map.of("leaderboard", leaderboard)
        );
    }

    @GetMapping("/{matchId}/prediction-context")
    public ResponseEntity<?> getPredictionContext(@PathVariable String matchId) {

        Integer matchExists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM matches WHERE id = ?",
            Integer.class,
            matchId
        );

        if (matchExists == null || matchExists == 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        List<Map<String, Object>> openOvers = jdbcTemplate.queryForList("""
            SELECT innings, over_number AS "over"
            FROM match_overs
            WHERE match_id = ? AND status = 'OPEN'
            ORDER BY innings DESC, over_number ASC
            LIMIT 1
            """, matchId);

        if (openOvers.isEmpty()) {
            return ResponseEntity.ok(
                Map.of("available", false)
            );
        }

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("available", true);
        result.putAll(openOvers.get(0));

        return ResponseEntity.ok(result);
    }
}
