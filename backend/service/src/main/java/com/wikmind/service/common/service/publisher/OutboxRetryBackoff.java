package com.wikmind.service.common.service.publisher;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/**
 * Exponential backoff with a cap and +/-20% jitter for failed outbox publishes.
 */
public class OutboxRetryBackoff {

    private static final double JITTER = 0.2;

    private final Duration initial;
    private final Duration max;
    private final DoubleSupplier random;

    public OutboxRetryBackoff(Duration initial, Duration max) {
        this(initial, max, () -> ThreadLocalRandom.current().nextDouble());
    }

    OutboxRetryBackoff(Duration initial, Duration max, DoubleSupplier random) {
        if (initial.isNegative() || initial.isZero() || max.compareTo(initial) < 0) {
            throw new IllegalArgumentException("Backoff requires 0 < initial <= max");
        }
        this.initial = initial;
        this.max = max;
        this.random = random;
    }

    /**
     * @param attempt number of attempts already made (1 for the first failure)
     */
    public Duration delayFor(int attempt) {
        int exponent = Math.max(0, Math.min(attempt - 1, 30));
        double baseMillis = Math.min((double) initial.toMillis() * Math.pow(2, exponent), (double) max.toMillis());
        double factor = 1 + JITTER * (2 * random.getAsDouble() - 1);
        long millis = (long) Math.min(baseMillis * factor, (double) max.toMillis());
        return Duration.ofMillis(Math.max(millis, initial.toMillis()));
    }
}
