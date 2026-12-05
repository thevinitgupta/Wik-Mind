package com.wikmind.worker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param maxAttempts   total processing attempts per job; must match the service's wikmind.processing.max-attempts
 * @param leaseDuration how long a claim stays valid without a heartbeat
 */
@ConfigurationProperties(prefix = "wikmind.processing")
public record ProcessingProperties(
        @DefaultValue Consumer consumer,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue Backoff backoff,
        @DefaultValue("10m") Duration leaseDuration,
        @DefaultValue("20") int heartbeatEveryChunks,
        @DefaultValue Enrichment enrichment,
        @DefaultValue Knowledge knowledge,
        @DefaultValue Embedding embedding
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
            @DefaultValue("3") int concurrency,
            @DefaultValue("30m") Duration maxPollInterval,
            @DefaultValue("3") int deliveryAttempts,
            @DefaultValue("5s") Duration deliveryBackoff
    ) {
    }

    public record Backoff(
            @DefaultValue("30s") Duration initial,
            @DefaultValue("4") double multiplier,
            @DefaultValue("30m") Duration max
    ) {
    }

    public record Enrichment(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0.2") double maxFailureRatio
    ) {
    }

    public record Knowledge(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0.2") double maxFailureRatio
    ) {
    }

    public record Embedding(
            @DefaultValue("32") int batchSize,
            @DefaultValue("768") int dimensions,
            @DefaultValue("search_document: ") String documentPrefix
    ) {
    }
}
