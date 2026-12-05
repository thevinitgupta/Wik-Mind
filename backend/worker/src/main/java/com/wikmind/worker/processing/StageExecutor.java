package com.wikmind.worker.processing;

import com.wikmind.common.processing.ProcessingStage;

/**
 * One pipeline stage. Executions must be idempotent: a retry re-runs the stage it failed in and must only
 * produce work that is still missing.
 */
public interface StageExecutor {

    ProcessingStage stage();

    void execute(ProcessingContext context);
}
