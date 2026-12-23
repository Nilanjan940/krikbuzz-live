package com.krikbuzz.ai;

import com.krikbuzz.websocket.BallWebSocketHandler;
import org.springframework.scheduling.annotation.Async;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AiCommentaryService {

    private final OllamaService ollamaService;
    private final JdbcTemplate jdbcTemplate;
    private final BallWebSocketHandler webSocketHandler;

    public AiCommentaryService(
            OllamaService ollamaService,
            JdbcTemplate jdbcTemplate,
            BallWebSocketHandler webSocketHandler) {
        this.ollamaService = ollamaService;
        this.jdbcTemplate = jdbcTemplate;
        this.webSocketHandler = webSocketHandler;
    }

    @Async("aiTaskExecutor")
    public void generateCommentary(String matchId, Map<String, Object> ball) {

        long sequence = ((Number) ball.get("seq")).longValue();
        String batsman = String.valueOf(ball.get("batsman"));
        int batterRuns = ((Number) ball.get("batterRuns")).intValue();
        int extras = ((Number) ball.get("extras")).intValue();
        int totalRuns = ((Number) ball.get("totalRuns")).intValue();
        boolean wicket = Boolean.TRUE.equals(ball.get("wicket"));

        Object extraValue = ball.get("extraType");
        String extraType = extraValue == null ? "extra" : String.valueOf(extraValue);

        String tone = selectTone(
                batsman, batterRuns, extras, totalRuns, wicket, extraType
        );

        String commentary = buildCommentary(
                tone, batsman, batterRuns, extras, totalRuns, wicket, extraType
        );

        try {
            jdbcTemplate.update("""
                UPDATE balls
                SET commentary = ?
                WHERE match_id = ? AND seq = ?
                """, commentary, matchId, sequence);

            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "commentary");
            event.put("matchId", matchId);
            event.put("seq", sequence);
            event.put("commentary", commentary);

            webSocketHandler.broadcastCommentary(matchId, event);

            System.out.println("AI commentary saved for ball #" + sequence);

        } catch (Exception ex) {
            System.err.println(
                "Could not save commentary for ball #" +
                sequence + ": " + ex.getMessage()
            );
        }
    }

    private String selectTone(
            String batsman, int batterRuns, int extras,
            int totalRuns, boolean wicket, String extraType) {

        String prompt = """
            Choose exactly ONE commentary tone:
            ENERGETIC
            NEUTRAL
            CALM

            Return only the label.

            Batter: %s
            Batter runs: %d
            Extras: %d
            Total runs: %d
            Wicket: %s
            Extra type: %s
            """.formatted(
                batsman, batterRuns, extras, totalRuns, wicket, extraType
            );

        try {
            String result = ollamaService.generate(prompt, 15);

            if (result != null) {
                String value = result.trim().toUpperCase();

                if (Pattern.matches("ENERGETIC[.!\\s]*", value)) return "ENERGETIC";
                if (Pattern.matches("NEUTRAL[.!\\s]*", value)) return "NEUTRAL";
                if (Pattern.matches("CALM[.!\\s]*", value)) return "CALM";
            }
        } catch (Exception ex) {
            System.err.println("Commentary tone AI unavailable: " + ex.getMessage());
        }

        return "NEUTRAL";
    }

    private String buildCommentary(
            String tone, String batsman, int batterRuns,
            int extras, int totalRuns, boolean wicket, String extraType) {

        String prefix = switch (tone) {
            case "ENERGETIC" -> "What a moment! ";
            case "CALM" -> "A measured delivery. ";
            default -> "";
        };

        if (wicket) {
            return prefix + "Wicket! " + batsman
                    + " is dismissed. " + totalRuns + " run(s) from the delivery.";
        }

        if (batterRuns == 6) return prefix + batsman + " scores six.";
        if (batterRuns == 4) return prefix + batsman + " scores four.";

        if (extras > 0) {
            return prefix + extraType + " adds "
                    + totalRuns + " run(s) to the total.";
        }

        if (totalRuns == 0) return prefix + "A dot ball.";

        return prefix + batsman + " scores " + batterRuns + " run(s).";
    }
}