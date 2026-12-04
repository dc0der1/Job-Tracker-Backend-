package com.example.jobTracker.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    private final AtomicLong now = new AtomicLong();
    private final RateLimiter limiter = new RateLimiter(now::get);

    @Test
    void allowsTheLimit_thenSaysHowLongToWait() {
        for (int i = 0; i < 5; i++) assertEquals(0, limiter.tryAcquire("register:1.2.3.4", 5, Duration.ofHours(1)));
        // One request comes back every 12 minutes (5 per hour).
        assertEquals(720, limiter.tryAcquire("register:1.2.3.4", 5, Duration.ofHours(1)));
    }

    @Test
    void refillsOverTime() {
        for (int i = 0; i < 5; i++) limiter.tryAcquire("k", 5, Duration.ofHours(1));
        now.addAndGet(Duration.ofMinutes(12).toNanos());
        assertEquals(0, limiter.tryAcquire("k", 5, Duration.ofHours(1)));
        assertTrue(limiter.tryAcquire("k", 5, Duration.ofHours(1)) > 0);
    }

    @Test
    void keysAreSeparate() {
        for (int i = 0; i < 5; i++) limiter.tryAcquire("register:1.1.1.1", 5, Duration.ofHours(1));
        assertTrue(limiter.tryAcquire("register:1.1.1.1", 5, Duration.ofHours(1)) > 0);
        assertEquals(0, limiter.tryAcquire("register:2.2.2.2", 5, Duration.ofHours(1)));
    }

    @Test
    void messagesRoundUpToMinutes() {
        assertEquals("You’re doing that too often. Please try again in a minute.", RateLimitFilter.message(5));
        assertEquals("You’re doing that too often. Please try again in 12 minutes.", RateLimitFilter.message(720));
    }
}
