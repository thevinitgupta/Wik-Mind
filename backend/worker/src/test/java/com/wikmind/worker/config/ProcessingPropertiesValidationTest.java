package com.wikmind.worker.config;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessingPropertiesValidationTest {
    @Test
    void rejectsUnsafeRetryConfiguration() {
        var invalid = new ProcessingProperties(
                new ProcessingProperties.Consumer(0, Duration.ZERO, 0, Duration.ZERO),
                0,
                new ProcessingProperties.Backoff(Duration.ZERO, 0.5, Duration.ZERO),
                Duration.ZERO,
                0,
                new ProcessingProperties.Enrichment(true, 2),
                new ProcessingProperties.Knowledge(true, -1),
                new ProcessingProperties.Embedding(0, 0, ""));

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(invalid)).isNotEmpty();
        }
    }
}
