package com.example.jobTracker.security;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Token buckets in memory: each key may make {@code limit} requests per
 * {@code window}, refilled gradually (so a burst is allowed, but a steady flood
 * isn't). Kept per server instance, so with N Cloud Run instances a visitor can
 * at most get N times the limit, which is still a hard ceiling.
 */
public class RateLimiter {

    /** Buckets untouched for this long are full again and can be dropped. */
    private static final long IDLE_NANOS = Duration.ofHours(2).toNanos();
    private static final int CLEANUP_EVERY = 10_000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();
    private final LongSupplier nanoTime;

    public RateLimiter() {
        this(System::nanoTime);
    }

    RateLimiter(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /**
     * Takes one request from the key's allowance.
     *
     * @return 0 if allowed, otherwise how many seconds until the next request would be
     */
    public long tryAcquire(String key, int limit, Duration window) {
        if (calls.incrementAndGet() % CLEANUP_EVERY == 0) removeIdle();
        long now = nanoTime.getAsLong();
        double perNano = limit / (double) window.toNanos();
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(limit, now));
        synchronized (bucket) {
            bucket.tokens = Math.min(limit, bucket.tokens + (now - bucket.updated) * perNano);
            bucket.updated = now;
            if (bucket.tokens >= 1) {
                bucket.tokens -= 1;
                return 0;
            }
            return Math.max(1, (long) Math.ceil((1 - bucket.tokens) / perNano / 1e9));
        }
    }

    private void removeIdle() {
        long now = nanoTime.getAsLong();
        buckets.values().removeIf(b -> now - b.updated > IDLE_NANOS);
    }

    private static final class Bucket {
        double tokens;
        long updated;

        Bucket(double tokens, long updated) {
            this.tokens = tokens;
            this.updated = updated;
        }
    }
}
