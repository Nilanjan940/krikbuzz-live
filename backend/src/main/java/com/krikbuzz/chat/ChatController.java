package com.krikbuzz.chat;

import com.krikbuzz.websocket.BallWebSocketHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/api/matches")
public class ChatController {

    private final JdbcTemplate jdbcTemplate;
    private final ChatModerationService moderationService;
    private final ChatRateLimiter rateLimiter;
    private final BallWebSocketHandler webSocketHandler;

    public ChatController(
            JdbcTemplate jdbcTemplate,
            ChatModerationService moderationService,
            ChatRateLimiter rateLimiter,
            BallWebSocketHandler webSocketHandler) {
        this.jdbcTemplate = jdbcTemplate;
        this.moderationService = moderationService;
        this.rateLimiter = rateLimiter;
        this.webSocketHandler = webSocketHandler;
    }

    public record ChatRequest(
        @NotBlank
        @Size(max = 500)
        String text
    ) {}


    @GetMapping("/{matchId}/chat")
    @ResponseBody
    public ResponseEntity<?> getChatHistory(@PathVariable String matchId) {

        Integer matchExists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM matches WHERE id = ?",
            Integer.class,
            matchId
        );

        if (matchExists == null || matchExists == 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        var messages = jdbcTemplate.queryForList("""
            SELECT
                c.id,
                c.match_id AS "matchId",
                c.user_id AS "userId",
                u.name,
                c.message AS text,
                c.created_at AS "createdAt"
            FROM chat_messages c
            JOIN users u ON u.id = c.user_id
            WHERE c.match_id = ?
            ORDER BY c.created_at DESC, c.id DESC
            LIMIT 100
            """, matchId);

        java.util.Collections.reverse(messages);

        return ResponseEntity.ok(Map.of("messages", messages));
    }
    @PostMapping("/{matchId}/chat")
    @ResponseBody
    public ResponseEntity<?> sendMessage(
            @PathVariable String matchId,
            @Valid @RequestBody ChatRequest request,
            Authentication authentication) {

        boolean isFan = authentication.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_FAN"));

        if (!isFan) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", "Only FAN accounts can send chat messages."));
        }

        Integer matchExists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM matches WHERE id = ?",
            Integer.class,
            matchId
        );

        if (matchExists == null || matchExists == 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        String message = request.text().trim();

        if (message.isBlank()) {
            return ResponseEntity.badRequest()
                .body(Map.of("error", "Message cannot be empty."));
        }

        if (!moderationService.isAllowed(message)) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", "Message rejected by content moderation."));
        }

        Map<String, Object> user = jdbcTemplate.queryForMap(
            "SELECT id, name FROM users WHERE email = ?",
            authentication.getName()
        );

        Long userId = ((Number) user.get("id")).longValue();
        String userName = (String) user.get("name");

        if (!rateLimiter.allowMessage(userId)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("error", "Chat rate limit exceeded. Maximum 5 messages per 10 seconds."));
        }

        Map<String, Object> inserted = jdbcTemplate.queryForMap("""
            INSERT INTO chat_messages (match_id, user_id, message)
            VALUES (?, ?, ?)
            RETURNING id, created_at
            """,
            matchId, userId, message
        );

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "chat");
        event.put("id", inserted.get("id"));
        event.put("matchId", matchId);
        event.put("userId", userId);
        event.put("name", userName);
        event.put("text", message);
        event.put("createdAt", inserted.get("created_at"));

        webSocketHandler.broadcastChat(matchId, event);

        return ResponseEntity.status(HttpStatus.CREATED).body(event);
    }
}