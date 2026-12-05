package com.wikmind.worker.processing;

import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import com.wikmind.worker.processing.failure.ProcessingException;

import java.time.Duration;
import java.util.Optional;

/**
 * Decides whether a failed attempt is retried, and after which delay.
 */
public class RetryPolicy {

    private final int maxAttempts;
    private final ProcessingProperties.Backoff backoff;

    public RetryPolicy(int maxAttempts, ProcessingProperties.Backoff backoff) {
        this.maxAttempts = maxAttempts;
        this.backoff = backoff;
    }

    /**
     * @param attemptCount attempts made so far, including the one that just failed
     * @return the delay before the next attempt, or empty if the job must fail
     */
    public Optional<Duration> nextDelay(int attemptCount, Throwable failure) {
        if (!isRetryable(failure) || attemptCount >= maxAttempts) {
            return Optional.empty();
        }
        double millis = backoff.initial().toMillis() * Math.pow(backoff.multiplier(), Math.max(0, attemptCount - 1));
        return Optional.of(Duration.ofMillis((long) Math.min(millis, backoff.max().toMillis())));
    }

    public static boolean isRetryable(Throwable failure) {
        // Unknown runtime failures are retried; the attempt cap is the safety net.
        return !(failure instanceof ProcessingException pe) || pe.retryable();
    }

    public static ProcessingErrorCode errorCode(Throwable failure) {
        return failure instanceof ProcessingException pe ? pe.errorCode() : ProcessingErrorCode.UNEXPECTED_ERROR;
    }
}
