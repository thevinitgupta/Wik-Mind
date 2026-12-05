package com.wikmind.worker.processing;

import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy(3,
            new ProcessingProperties.Backoff(Duration.ofSeconds(30), 4, Duration.ofMinutes(5)));

    @Test
    void backsOffExponentiallyUpToCap() {
        var failure = new RetryableProcessingException(ProcessingErrorCode.STORAGE_UNAVAILABLE, "down");

        assertThat(policy.nextDelay(1, failure)).contains(Duration.ofSeconds(30));
        assertThat(policy.nextDelay(2, failure)).contains(Duration.ofMinutes(2));
        assertThat(new RetryPolicy(10, new ProcessingProperties.Backoff(Duration.ofSeconds(30), 4, Duration.ofMinutes(5)))
                .nextDelay(5, failure)).contains(Duration.ofMinutes(5));
    }

    @Test
    void stopsWhenAttemptsExhaustedOrFailureIsPermanent() {
        assertThat(policy.nextDelay(3, new IllegalStateException())).isEmpty();
        assertThat(policy.nextDelay(1, new NonRetryableProcessingException(ProcessingErrorCode.CORRUPT_DOCUMENT, "bad")))
                .isEmpty();
    }

    @Test
    void unknownFailuresAreRetryableWithGenericCode() {
        assertThat(RetryPolicy.isRetryable(new IllegalStateException())).isTrue();
        assertThat(RetryPolicy.errorCode(new IllegalStateException())).isEqualTo(ProcessingErrorCode.UNEXPECTED_ERROR);
    }
}
