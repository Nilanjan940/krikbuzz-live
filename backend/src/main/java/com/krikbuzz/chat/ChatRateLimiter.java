package com.krikbuzz.chat;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ChatRateLimiter {

    private static final int MAX_MESSAGES = 5;
    private static final long WINDOW_SECONDS = 10;

    private final ConcurrentHashMap<Long, Deque<Instant>> userMessages =
        new ConcurrentHashMap<>();

    public boolean allowMessage(Long userId) {
        Deque<Instant> timestamps = userMessages.computeIfAbsent(
            userId, key -> new ArrayDeque<>()
        );

        synchronized (timestamps) {
            Instant now = Instant.now();
            Instant cutoff = now.minusSeconds(WINDOW_SECONDS);

            while (!timestamps.isEmpty()
                    && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.removeFirst();
            }

            if (timestamps.size() >= MAX_MESSAGES) {
                return false;
            }

            timestamps.addLast(now);
            return true;
        }
    }
}