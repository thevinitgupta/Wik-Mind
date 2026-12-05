package com.wikmind.common.event;

import java.util.UUID;

/**
 * Contract for messages on {@link com.wikmind.common.kafka.KafkaTopics#PROCESSING_JOBS}.
 * The Kafka message key is {@code processingJobId}; {@code attempt} is the job's attempt_count at queue time.
 */
public record ProcessingJobQueuedEvent(
        UUID eventId,
        UUID processingJobId,
        UUID sourceVersionId,
        UUID sourceId,
        UUID workspaceId,
        int attempt
) {
}
