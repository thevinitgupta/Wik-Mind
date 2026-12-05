package com.wikmind.service.source.entity.dto;

import com.wikmind.common.processing.ProcessingStage;

import java.time.Instant;
import java.util.UUID;

public record ProcessingJobSummary(
        UUID sourceVersionId,
        ProcessingStage stage,
        int attempt,
        int maxAttempts,
        String errorCode,
        Instant nextAttemptAt
) {
}
