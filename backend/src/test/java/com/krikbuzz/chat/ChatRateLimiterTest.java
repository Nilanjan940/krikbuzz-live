package com.krikbuzz.chat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class ChatRateLimiterTest {

    @Test
    void allowsFiveMessagesAndRejectsSixth() {
        ChatRateLimiter limiter = new ChatRateLimiter();

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.allowMessage(100L));
        }

        assertFalse(limiter.allowMessage(100L));
    }

    @Test
    void keepsLimitsIndependentForDifferentUsers() {
        ChatRateLimiter limiter = new ChatRateLimiter();

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.allowMessage(100L));
        }

        assertFalse(limiter.allowMessage(100L));
        assertTrue(limiter.allowMessage(200L));
    }

    @Test
    void concurrentRequestsCannotExceedLimit() throws Exception {
        ChatRateLimiter limiter = new ChatRateLimiter();
        int requestCount = 50;

        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch ready = new CountDownLatch(10);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Boolean>> results = new ArrayList<>();

            for (int i = 0; i < requestCount; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return limiter.allowMessage(300L);
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int accepted = 0;

            for (Future<Boolean> result : results) {
                if (result.get(5, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }

            assertEquals(5, accepted);
        } finally {
            executor.shutdownNow();
        }
    }
}
