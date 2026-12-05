package com.wikmind.service.source.utils;

import com.wikmind.service.source.entity.Source;
import com.wikmind.service.source.entity.SourceVersion;
import com.wikmind.service.source.entity.dto.SourceResponse;
import com.wikmind.service.source.entity.dto.SourceVersionSummary;
import com.wikmind.service.source.entity.dto.ProcessingJobSummary;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.Map;

@Component
public class SourceMapper {

    public SourceResponse toResponse(@NonNull Source source) {
        return toResponse(source, Map.of());
    }

    public SourceResponse toResponse(@NonNull Source source, Map<UUID, ProcessingJobSummary> jobs) {
        SourceVersion latestVersion = source.getLatestVersion();

        SourceVersionSummary latestVersionResponse = getLatestVersionResponse(latestVersion,
                latestVersion == null ? null : jobs.get(latestVersion.getId()));

        return new SourceResponse(
                source.getId(),
                source.getWorkspace().getId(),
                source.getName(),
                source.getType(),
                latestVersionResponse,
                source.getCreatedAt(),
                source.getUpdatedAt()
        );
    }

    private static @Nullable SourceVersionSummary getLatestVersionResponse(SourceVersion latestVersion, ProcessingJobSummary job) {
        SourceVersionSummary latestVersionResponse = null;

        if (latestVersion != null) {
            latestVersionResponse = new SourceVersionSummary(
                    latestVersion.getId(),
                    latestVersion.getVersionNumber(),
                    latestVersion.getName(),
                    latestVersion.getStatus(),
                    latestVersion.getMimeType(),
                    latestVersion.getSize(),
                    latestVersion.getCreatedAt(),
                    job == null ? null : job.stage(),
                    job == null ? null : job.attempt(),
                    job == null ? null : job.maxAttempts(),
                    job == null ? null : job.errorCode(),
                    job == null ? null : job.nextAttemptAt()
            );
        }
        return latestVersionResponse;
    }
}
