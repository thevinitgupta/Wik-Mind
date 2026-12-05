package com.wikmind.worker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Duration;

/**
 * @param maxAttempts   total processing attempts per job; must match the service's wikmind.processing.max-attempts
 * @param leaseDuration how long a claim stays valid without a heartbeat
 */
@ConfigurationProperties(prefix = "wikmind.processing")
@Validated
public record ProcessingProperties(
        @DefaultValue @Valid Consumer consumer,
        @DefaultValue("3") @Positive int maxAttempts,
        @DefaultValue @Valid Backoff backoff,
        @DefaultValue("10m") @NotNull Duration leaseDuration,
        @DefaultValue("20") @Positive int heartbeatEveryChunks,
        @DefaultValue @Valid Enrichment enrichment,
        @DefaultValue @Valid Knowledge knowledge,
        @DefaultValue @Valid Embedding embedding
) {
    public ProcessingProperties(Consumer consumer, int maxAttempts, Backoff backoff,
                                Duration leaseDuration, int heartbeatEveryChunks) {
        this(consumer, maxAttempts, backoff, leaseDuration, heartbeatEveryChunks,
                new Enrichment(true, 0.2), new Knowledge(true, 0.2),
                new Embedding(32, 768, "search_document: "));
    }


    /**
     * @param concurrency       listener threads; should equal the topic partition count
     * @param maxPollInterval   must exceed the worst-case time to process one job (one record per poll)
     * @param deliveryAttempts  in-listener attempts for infrastructure failures before dead-lettering
     * @param deliveryBackoff   fixed delay between those attempts
     */
    public record Consumer(
            @DefaultValue("3") @Positive int concurrency,
            @DefaultValue("30m") @NotNull Duration maxPollInterval,
            @DefaultValue("3") @Positive int deliveryAttempts,
            @DefaultValue("5s") @NotNull Duration deliveryBackoff
    ) {
    }

    public record Backoff(
            @DefaultValue("30s") @NotNull Duration initial,
            @DefaultValue("4") @Min(1) double multiplier,
            @DefaultValue("30m") @NotNull Duration max
    ) {
    }

    public record Enrichment(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0.2") @Min(0) @Max(1) double maxFailureRatio
    ) {
    }

    public record Knowledge(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0.2") @Min(0) @Max(1) double maxFailureRatio
    ) {
    }

    public record Embedding(
            @DefaultValue("32") @Positive int batchSize,
            @DefaultValue("768") @Positive int dimensions,
            @DefaultValue("search_document: ") String documentPrefix
    ) {
    }
}
