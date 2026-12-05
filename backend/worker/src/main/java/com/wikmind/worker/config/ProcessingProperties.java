package com.wikmind.worker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "wikmind.processing")
public record ProcessingProperties(
        @DefaultValue Consumer consumer
) {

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
}
