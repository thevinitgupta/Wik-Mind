package com.wikmind.service.common.utils;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.service.source.entity.ProcessingJob;

import java.util.UUID;

public final class ProcessingJobEventMapper {

    private ProcessingJobEventMapper() {
    }

    public static ProcessingJobQueuedEvent toQueuedEvent(UUID eventId, ProcessingJob savedJob) {
        return new ProcessingJobQueuedEvent(
                eventId,
                savedJob.getId(),
                savedJob.getSourceVersion().getId(),
                savedJob.getSourceVersion().getSource().getId(),
                savedJob.getSourceVersion().getSource().getWorkspace().getId(),
                savedJob.getAttemptCount()
        );
    }
}
