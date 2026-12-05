package com.wikmind.service.common.service.publisher;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxRetryBackoffTest {

    private static final double NO_JITTER = 0.5;

    @Test
    void doublesDelayPerAttempt() {
        OutboxRetryBackoff backoff = new OutboxRetryBackoff(Duration.ofSeconds(5), Duration.ofMinutes(15), () -> NO_JITTER);

        assertThat(backoff.delayFor(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(backoff.delayFor(2)).isEqualTo(Duration.ofSeconds(10));
        assertThat(backoff.delayFor(4)).isEqualTo(Duration.ofSeconds(40));
    }

    @Test
    void capsAtMaxDelayIncludingJitter() {
        OutboxRetryBackoff backoff = new OutboxRetryBackoff(Duration.ofSeconds(5), Duration.ofMinutes(15), () -> 1.0);

        assertThat(backoff.delayFor(50)).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void neverGoesBelowInitialDelay() {
        OutboxRetryBackoff backoff = new OutboxRetryBackoff(Duration.ofSeconds(5), Duration.ofMinutes(15), () -> 0.0);

        assertThat(backoff.delayFor(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(backoff.delayFor(0)).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void rejectsInvalidBounds() {
        assertThatThrownBy(() -> new OutboxRetryBackoff(Duration.ofMinutes(5), Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
