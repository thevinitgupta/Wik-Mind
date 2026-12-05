package com.wikmind.worker.processing;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.observability.PipelineMetrics;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Claims a job, runs the stages from the persisted checkpoint stage onwards and records exactly one outcome.
 */
@Service
public class DefaultProcessingJobProcessor implements ProcessingJobProcessor {

    private static final Logger log = LoggerFactory.getLogger(DefaultProcessingJobProcessor.class);

    private final ProcessingJobLifecycleRepository lifecycle;
    private final Map<ProcessingStage, StageExecutor> executors = new EnumMap<>(ProcessingStage.class);
    private final RetryPolicy retryPolicy;
    private final Duration lease;
    private final String workerId;
    private final PipelineMetrics metrics;

    public DefaultProcessingJobProcessor(
            ProcessingJobLifecycleRepository lifecycle,
            List<StageExecutor> stageExecutors,
            ProcessingProperties properties,
            PipelineMetrics metrics
    ) {
        this(lifecycle, stageExecutors, properties, defaultWorkerId(), metrics);
    }

    DefaultProcessingJobProcessor(
            ProcessingJobLifecycleRepository lifecycle,
            List<StageExecutor> stageExecutors,
            ProcessingProperties properties,
            String workerId
    ) {
        this(lifecycle, stageExecutors, properties, workerId,
                new PipelineMetrics(new SimpleMeterRegistry()));
    }

    DefaultProcessingJobProcessor(
            ProcessingJobLifecycleRepository lifecycle,
            List<StageExecutor> stageExecutors,
            ProcessingProperties properties,
            String workerId,
            PipelineMetrics metrics
    ) {
        this.lifecycle = lifecycle;
        for (StageExecutor executor : stageExecutors) {
            if (executors.put(executor.stage(), executor) != null) {
                throw new IllegalStateException("Duplicate StageExecutor for " + executor.stage());
            }
        }
        this.retryPolicy = new RetryPolicy(properties.maxAttempts(), properties.backoff());
        this.lease = properties.leaseDuration();
        this.workerId = workerId;
        this.metrics = metrics;
    }

    @Override
    public void process(ProcessingJobQueuedEvent event) {
        UUID jobId = event.processingJobId();

        if (!lifecycle.claim(jobId, event.attempt(), workerId, lease)) {
            metrics.job("claim_rejected", null);
            log.debug("Skipping duplicate, stale or not-yet-due event {} (attempt {})", event.eventId(), event.attempt());
            return;
        }
        metrics.job("claimed", null);

        Optional<ProcessingContext> loaded = lifecycle.loadContext(jobId);
        if (loaded.isEmpty()) {
            log.warn("Claimed job {} disappeared before processing", jobId);
            return;
        }

        try (ProcessingContext context = loaded.get()) {
            run(context);
        } catch (LeaseLostException e) {
            log.warn("Lease lost for job {}; another attempt owns it now", jobId);
        }
    }

    private void run(ProcessingContext context) {
        UUID jobId = context.jobId();
        try {
            for (ProcessingStage stage : ProcessingStage.values()) {
                if (stage.ordinal() < context.startStage().ordinal()) {
                    continue;
                }
                if (!lifecycle.heartbeat(jobId, workerId, stage, lease)) {
                    throw new LeaseLostException();
                }
                StageExecutor executor = executors.get(stage);
                if (executor == null) {
                    throw new IllegalStateException("No StageExecutor registered for " + stage);
                }
                Timer.Sample timer = metrics.stageStarted();
                try (var ignored = org.slf4j.MDC.putCloseable("stage", stage.name())) {
                    log.info("Running stage {} (attempt {})", stage, context.attempt());
                    executor.execute(context);
                } finally {
                    metrics.stageStopped(timer, stage);
                }
            }
        } catch (LeaseLostException e) {
            throw e;
        } catch (RuntimeException e) {
            handleFailure(context, e);
            return;
        }

        if (!lifecycle.complete(jobId, workerId)) {
            throw new LeaseLostException();
        }
        log.info("Processing job {} completed", jobId);
        metrics.job("completed", null);
    }

    private void handleFailure(ProcessingContext context, RuntimeException failure) {
        String errorCode = RetryPolicy.errorCode(failure).name();
        String message = failure.getClass().getSimpleName() + ": " + failure.getMessage();
        Optional<Duration> delay = retryPolicy.nextDelay(context.attempt(), failure);

        boolean recorded;
        if (delay.isPresent()) {
            log.warn("Attempt {} of job {} failed ({}); retrying in {}", context.attempt(), context.jobId(), errorCode, delay.get(), failure);
            recorded = lifecycle.requeue(context.jobId(), workerId, delay.get(), errorCode, message);
            metrics.job("requeued", errorCode);
        } else {
            log.error("Job {} failed permanently ({}) after attempt {}", context.jobId(), errorCode, context.attempt(), failure);
            recorded = lifecycle.fail(context.jobId(), workerId, errorCode, message);
            metrics.job("failed", errorCode);
        }
        if (!recorded) {
            throw new LeaseLostException();
        }
    }

    private static String defaultWorkerId() {
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            host = "worker";
        }
        String id = host + "-" + UUID.randomUUID().toString().substring(0, 8);
        return id.length() <= 100 ? id : id.substring(id.length() - 100);
    }

    static final class LeaseLostException extends RuntimeException {
        LeaseLostException() {
            super(null, null, false, false);
        }
    }
}
