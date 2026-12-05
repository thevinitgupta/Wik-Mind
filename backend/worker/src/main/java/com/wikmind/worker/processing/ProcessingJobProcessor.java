package com.wikmind.worker.processing;

import com.wikmind.common.event.ProcessingJobQueuedEvent;

/**
 * Runs a queued processing job. Implementations must persist the job outcome (completed, requeued or failed)
 * before returning, because the Kafka offset is committed as soon as this method returns.
 */
public interface ProcessingJobProcessor {

    void process(ProcessingJobQueuedEvent event);
}
