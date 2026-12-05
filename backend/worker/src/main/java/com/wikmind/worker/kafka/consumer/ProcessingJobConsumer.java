package com.wikmind.worker.kafka.consumer;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.common.kafka.KafkaTopics;
import com.wikmind.worker.config.KafkaConsumerConfig;
import com.wikmind.worker.processing.ProcessingJobProcessor;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ProcessingJobConsumer {

    private final ProcessingJobProcessor processor;

    public ProcessingJobConsumer(ProcessingJobProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(
            id = "processing-job-consumer",
            idIsGroup = false,
            topics = KafkaTopics.PROCESSING_JOBS,
            containerFactory = KafkaConsumerConfig.PROCESSING_JOB_CONTAINER_FACTORY
    )
    public void onProcessingJobQueued(ProcessingJobQueuedEvent event) {
        validate(event);

        try (var ignoredEvent = MDC.putCloseable("eventId", event.eventId().toString());
             var ignoredJob = MDC.putCloseable("jobId", event.processingJobId().toString());
             var ignoredVersion = MDC.putCloseable("sourceVersionId", event.sourceVersionId().toString());
             var ignoredWorkspace = MDC.putCloseable("workspaceId", event.workspaceId().toString());
             var ignoredAttempt = MDC.putCloseable("attempt", Integer.toString(event.attempt()))) {
            processor.process(event);
        }
    }

    private static void validate(ProcessingJobQueuedEvent event) {
        if (event == null
                || event.eventId() == null
                || event.processingJobId() == null
                || event.sourceVersionId() == null
                || event.workspaceId() == null
                || event.attempt() < 0) {
            // Non-retryable: routed straight to the DLT by the error handler.
            throw new IllegalArgumentException("Invalid ProcessingJobQueuedEvent: " + event);
        }
    }
}
