package com.wikmind.service.source.repository;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.service.source.entity.dto.ProcessingJobSummary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class SourceProcessingRepository {
    private final JdbcClient jdbc;
    private final int maxAttempts;

    public SourceProcessingRepository(JdbcClient jdbc,
                                      @org.springframework.beans.factory.annotation.Value("${wikmind.processing.max-attempts:3}") int maxAttempts) {
        this.jdbc = jdbc;
        this.maxAttempts = maxAttempts;
    }

    public Map<UUID, ProcessingJobSummary> findJobs(Collection<UUID> versionIds) {
        if (versionIds.isEmpty()) return Map.of();
        String placeholders = versionIds.stream().map(id -> "?").collect(Collectors.joining(","));
        var statement = jdbc.sql("""
                SELECT source_version_id, processing_stage, attempt_count, last_error_code, next_attempt_at
                FROM processing_jobs
                WHERE source_version_id IN (%s)
                """.formatted(placeholders));
        int index = 1;
        for (UUID id : versionIds) statement.param(index++, id);
        return statement.query((rs, row) -> new ProcessingJobSummary(
                rs.getObject("source_version_id", UUID.class),
                ProcessingStage.valueOf(rs.getString("processing_stage")),
                rs.getInt("attempt_count"),
                maxAttempts,
                rs.getString("last_error_code"),
                rs.getTimestamp("next_attempt_at") == null ? null : rs.getTimestamp("next_attempt_at").toInstant()
        )).list().stream().collect(Collectors.toMap(ProcessingJobSummary::sourceVersionId, Function.identity()));
    }
}
