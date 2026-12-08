package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.exception.ValidationException;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Sliding-window per-user rate limiter for NL-BI queries.
 */
public class BiRateLimiter {

    private final int maxRequestsPerMinute;
    private final Clock clock;
    private final Map<Integer, Deque<Instant>> requestTimestamps = new HashMap<>();

    public BiRateLimiter(int maxRequestsPerMinute) {
        this(maxRequestsPerMinute, Clock.systemUTC());
    }

    public BiRateLimiter(int maxRequestsPerMinute, Clock clock) {
        if (maxRequestsPerMinute <= 0) {
            throw new IllegalArgumentException("maxRequestsPerMinute harus lebih dari 0.");
        }
        this.maxRequestsPerMinute = maxRequestsPerMinute;
        this.clock = Objects.requireNonNull(clock, "clock tidak boleh null");
    }

    /**
     * Checks and records one request quota unit for {@code userId}.
     *
     * @param userId authenticated user ID
     * @throws ValidationException if the user exceeded the per-minute quota
     */
    public synchronized void checkAndConsume(int userId) throws ValidationException {
        Instant now = clock.instant();
        Instant windowStart = now.minusSeconds(60);
        Deque<Instant> timestamps = requestTimestamps.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(windowStart)) {
            timestamps.pollFirst();
        }
        if (timestamps.size() >= maxRequestsPerMinute) {
            throw new ValidationException(
                    "Batas pemakaian tercapai (maksimal " + maxRequestsPerMinute
                            + " pertanyaan per menit). Silakan tunggu sebentar."
            );
        }
        timestamps.addLast(now);
    }
}
