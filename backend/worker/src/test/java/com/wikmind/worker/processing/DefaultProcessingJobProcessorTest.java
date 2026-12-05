package com.wikmind.worker.processing;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.observability.PipelineMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DefaultProcessingJobProcessorTest {

    private static final String WORKER = "worker-1";

    private final ProcessingJobLifecycleRepository lifecycle = mock(ProcessingJobLifecycleRepository.class);
    private final ProcessingProperties properties = new ProcessingProperties(
            new ProcessingProperties.Consumer(3, Duration.ofMinutes(30), 3, Duration.ofSeconds(5)),
            3,
            new ProcessingProperties.Backoff(Duration.ofSeconds(30), 4, Duration.ofMinutes(30)),
            Duration.ofMinutes(10),
            20);
    private final UUID jobId = UUID.randomUUID();
    private final ProcessingJobQueuedEvent event = new ProcessingJobQueuedEvent(
            UUID.randomUUID(), jobId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 0);
    private final List<ProcessingStage> executed = new ArrayList<>();
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    @BeforeEach
    void setUp() {
        when(lifecycle.claim(jobId, 0, WORKER, properties.leaseDuration())).thenReturn(true);
        when(lifecycle.heartbeat(eq(jobId), eq(WORKER), any(), any())).thenReturn(true);
        when(lifecycle.complete(jobId, WORKER)).thenReturn(true);
        when(lifecycle.requeue(any(), any(), any(), any(), any())).thenReturn(true);
        when(lifecycle.fail(any(), any(), any(), any())).thenReturn(true);
    }

    @Test
    void skipsWhenClaimRejected() {
        when(lifecycle.claim(jobId, 0, WORKER, properties.leaseDuration())).thenReturn(false);

        processor(recording(ProcessingStage.EXTRACTION)).process(event);

        verify(lifecycle, never()).loadContext(any());
        assertThat(executed).isEmpty();
        assertThat(meterRegistry.counter("wikmind.jobs.claim_rejected", "errorCode", "none").count())
                .isEqualTo(1);
    }

    @Test
    void runsStagesFromCheckpointAndCompletes() {
        givenContext(1, ProcessingStage.EMBEDDING);

        processor(recording(ProcessingStage.CHUNKING), recording(ProcessingStage.EMBEDDING),
                recording(ProcessingStage.KNOWLEDGE_GRAPH), recording(ProcessingStage.INDEXING))
                .process(event);

        assertThat(executed).containsExactly(ProcessingStage.EMBEDDING, ProcessingStage.KNOWLEDGE_GRAPH,
                ProcessingStage.INDEXING);
        verify(lifecycle).complete(jobId, WORKER);
        assertThat(meterRegistry.counter("wikmind.jobs.completed", "errorCode", "none").count()).isEqualTo(1);
        assertThat(meterRegistry.get("wikmind.stage.duration").timers()).isNotEmpty();
    }

    @Test
    void requeuesRetryableFailureWithBackoff() {
        givenContext(1, ProcessingStage.EXTRACTION);

        processor(failing(ProcessingStage.EXTRACTION, new IllegalStateException("s3 down"))).process(event);

        verify(lifecycle).requeue(eq(jobId), eq(WORKER), eq(Duration.ofSeconds(30)), eq("UNEXPECTED_ERROR"), anyString());
        verify(lifecycle, never()).complete(any(), any());
    }

    @Test
    void failsOnPermanentErrorOrExhaustedAttempts() {
        givenContext(1, ProcessingStage.EXTRACTION);
        processor(failing(ProcessingStage.EXTRACTION,
                new NonRetryableProcessingException(ProcessingErrorCode.CORRUPT_DOCUMENT, "bad pdf"))).process(event);
        verify(lifecycle).fail(eq(jobId), eq(WORKER), eq("CORRUPT_DOCUMENT"), anyString());

        givenContext(3, ProcessingStage.EXTRACTION);
        processor(failing(ProcessingStage.EXTRACTION, new IllegalStateException("again"))).process(event);
        verify(lifecycle).fail(eq(jobId), eq(WORKER), eq("UNEXPECTED_ERROR"), anyString());
        verify(lifecycle, never()).requeue(any(), any(), any(), any(), any());
    }

    @Test
    void stopsWithoutOutcomeWhenLeaseLost() {
        givenContext(1, ProcessingStage.EXTRACTION);
        when(lifecycle.heartbeat(eq(jobId), eq(WORKER), any(), any())).thenReturn(false);

        processor(recording(ProcessingStage.EXTRACTION)).process(event);

        assertThat(executed).isEmpty();
        verify(lifecycle, never()).complete(any(), any());
        verify(lifecycle, never()).fail(any(), any(), any(), any());
        verify(lifecycle, never()).requeue(any(), any(), any(), any(), any());
    }

    private void givenContext(int attempt, ProcessingStage stage) {
        when(lifecycle.loadContext(jobId)).thenReturn(Optional.of(new ProcessingContext(
                jobId, attempt, event.sourceVersionId(), event.sourceId(), event.workspaceId(),
                "key", "application/pdf", "a.pdf", 10L, stage)));
    }

    private DefaultProcessingJobProcessor processor(StageExecutor... executors) {
        return new DefaultProcessingJobProcessor(lifecycle, List.of(executors), properties, WORKER,
                new PipelineMetrics(meterRegistry));
    }

    private StageExecutor recording(ProcessingStage stage) {
        return executor(stage, () -> executed.add(stage));
    }

    private StageExecutor failing(ProcessingStage stage, RuntimeException failure) {
        return executor(stage, () -> {
            throw failure;
        });
    }

    private static StageExecutor executor(ProcessingStage stage, Runnable action) {
        return new StageExecutor() {
            @Override
            public ProcessingStage stage() {
                return stage;
            }

            @Override
            public void execute(ProcessingContext context) {
                action.run();
            }
        };
    }
}
