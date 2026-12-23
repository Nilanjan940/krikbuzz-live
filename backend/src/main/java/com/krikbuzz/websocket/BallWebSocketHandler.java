package com.krikbuzz.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class BallWebSocketHandler extends TextWebSocketHandler {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    private final Object lock = new Object();

    private final Map<String, Set<WebSocketSession>> matchSessions =
            new ConcurrentHashMap<>();

    private final Map<String, String> sessionMatches =
            new ConcurrentHashMap<>();

    public BallWebSocketHandler(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session)
            throws Exception {

        Map<String, String> params = parseQuery(session);

        String matchId = params.get("matchId");
        String sinceValue = params.getOrDefault("since", "0");

        if (matchId == null || matchId.isBlank()) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }

        long since;

        try {
            since = Long.parseLong(sinceValue);
            if (since < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }

        synchronized (lock) {

            Integer exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM matches WHERE id = ?",
                    Integer.class,
                    matchId
            );

            if (exists == null || exists == 0) {
                session.close(CloseStatus.NOT_ACCEPTABLE);
                return;
            }

            List<Map<String, Object>> missedBalls =
                    jdbcTemplate.queryForList("""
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

            // Replay all missed balls before registering for live delivery.
            for (Map<String, Object> ball : missedBalls) {
                sendBall(session, ball);
            }

            matchSessions
                    .computeIfAbsent(matchId, key -> ConcurrentHashMap.newKeySet())
                    .add(session);

            sessionMatches.put(session.getId(), matchId);
        }
    }

    public void broadcast(String matchId, Map<String, Object> ball) {

        synchronized (lock) {

            Set<WebSocketSession> sessions = matchSessions.get(matchId);

            if (sessions == null || sessions.isEmpty()) {
                return;
            }

            List<WebSocketSession> failedSessions = new ArrayList<>();

            for (WebSocketSession session : sessions) {
                try {
                    if (session.isOpen()) {
                        sendBall(session, ball);
                    } else {
                        failedSessions.add(session);
                    }
                } catch (Exception ex) {
                    failedSessions.add(session);
                }
            }

            for (WebSocketSession failed : failedSessions) {
                removeSession(failed);
            }
        }
    }

    public void broadcastChat(String matchId, Map<String, Object> event) {

        synchronized (lock) {
            Set<WebSocketSession> sessions = matchSessions.get(matchId);

            if (sessions == null || sessions.isEmpty()) {
                return;
            }

            List<WebSocketSession> failedSessions = new ArrayList<>();

            for (WebSocketSession session : sessions) {
                try {
                    if (session.isOpen()) {
                        Map<String, Object> message =
                            new LinkedHashMap<>(event);

                        message.put("type", "chat");

                        session.sendMessage(
                            new TextMessage(
                                objectMapper.writeValueAsString(message)
                            )
                        );
                    } else {
                        failedSessions.add(session);
                    }
                } catch (Exception ex) {
                    failedSessions.add(session);
                }
            }

            for (WebSocketSession failed : failedSessions) {
                removeSession(failed);
            }
        }
    }
    public void broadcastCommentary(
            String matchId,
            Map<String, Object> event) {

        synchronized (lock) {
            Set<WebSocketSession> sessions = matchSessions.get(matchId);

            if (sessions == null || sessions.isEmpty()) {
                return;
            }

            List<WebSocketSession> failedSessions = new ArrayList<>();

            for (WebSocketSession session : sessions) {
                try {
                    if (session.isOpen()) {
                        session.sendMessage(
                            new TextMessage(
                                objectMapper.writeValueAsString(event)
                            )
                        );
                    } else {
                        failedSessions.add(session);
                    }
                } catch (Exception ex) {
                    failedSessions.add(session);
                }
            }

            for (WebSocketSession failed : failedSessions) {
                removeSession(failed);
            }
        }
    }
    private void sendBall(
            WebSocketSession session,
            Map<String, Object> ball) throws IOException {

        Map<String, Object> message = new LinkedHashMap<>(ball);
        message.put("type", "ball");

        session.sendMessage(
                new TextMessage(objectMapper.writeValueAsString(message))
        );
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status) {
        synchronized (lock) {
            removeSession(session);
        }
    }

    private void removeSession(WebSocketSession session) {

        String matchId = sessionMatches.remove(session.getId());

        if (matchId == null) {
            return;
        }

        Set<WebSocketSession> sessions = matchSessions.get(matchId);

        if (sessions != null) {
            sessions.remove(session);

            if (sessions.isEmpty()) {
                matchSessions.remove(matchId);
            }
        }
    }

    private Map<String, String> parseQuery(WebSocketSession session) {

        Map<String, String> result = new LinkedHashMap<>();

        if (session.getUri() == null ||
                session.getUri().getRawQuery() == null) {
            return result;
        }

        String query = session.getUri().getRawQuery();

        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0], StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8)
                    : "";

            result.put(key, value);
        }

        return result;
    }
}