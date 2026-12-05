package com.wikmind.worker.kafka.consumer;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.worker.processing.ProcessingJobProcessor;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessingJobConsumerTest {

    private final ProcessingJobQueuedEvent event = new ProcessingJobQueuedEvent(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 0);

    @Test
    void delegatesWithMdcAndClearsItAfterwards() {
        Map<String, String> seen = new HashMap<>();
        ProcessingJobProcessor processor = e -> {
            assertThat(e).isSameAs(event);
            seen.putAll(MDC.getCopyOfContextMap());
        };

        new ProcessingJobConsumer(processor).onProcessingJobQueued(event);

        assertThat(seen)
                .containsEntry("eventId", event.eventId().toString())
                .containsEntry("jobId", event.processingJobId().toString())
                .containsEntry("sourceVersionId", event.sourceVersionId().toString())
                .containsEntry("workspaceId", event.workspaceId().toString());
        assertThat(MDC.get("jobId")).isNull();
    }

    @Test
    void clearsMdcWhenProcessorFails() {
        ProcessingJobProcessor processor = e -> {
            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> new ProcessingJobConsumer(processor).onProcessingJobQueued(event))
                .isInstanceOf(IllegalStateException.class);
        assertThat(MDC.get("jobId")).isNull();
    }

    @Test
    void rejectsIncompleteEventsWithoutCallingProcessor() {
        ProcessingJobProcessor processor = e -> {
            throw new AssertionError("must not be called");
        };
        var incomplete = new ProcessingJobQueuedEvent(UUID.randomUUID(), null, UUID.randomUUID(), null, UUID.randomUUID(), 0);

        assertThatThrownBy(() -> new ProcessingJobConsumer(processor).onProcessingJobQueued(incomplete))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
