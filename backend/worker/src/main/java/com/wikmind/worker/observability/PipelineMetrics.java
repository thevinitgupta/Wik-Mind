package com.wikmind.worker.observability;

import com.wikmind.common.processing.ProcessingStage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class PipelineMetrics {
    private final MeterRegistry registry;

    public PipelineMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void job(String outcome, String errorCode) {
        Counter.builder("wikmind.jobs." + outcome)
                .tag("errorCode", errorCode == null ? "none" : errorCode)
                .register(registry)
                .increment();
    }

    public Timer.Sample stageStarted() {
        return Timer.start(registry);
    }

    public void stageStopped(Timer.Sample sample, ProcessingStage stage) {
        sample.stop(Timer.builder("wikmind.stage.duration").tag("stage", stage.name()).register(registry));
    }

    public void aiCall(String task, String outcome) {
        Counter.builder("wikmind.ai.calls")
                .tag("task", task)
                .tag("outcome", outcome)
                .register(registry)
                .increment();
    }

    public void aiCacheHit() {
        Counter.builder("wikmind.ai.cache.hits").register(registry).increment();
    }

    public void embeddingBatch(int size) {
        DistributionSummary.builder("wikmind.embedding.batch.size").register(registry).record(size);
    }
}
