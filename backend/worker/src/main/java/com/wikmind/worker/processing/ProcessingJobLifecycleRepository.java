package com.wikmind.worker.processing;

import com.wikmind.common.processing.ProcessingJobSql;
import com.wikmind.common.processing.ProcessingStage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Conditional state transitions for processing jobs. Every write after the claim is guarded by
 * {@code worker_id} and {@code PROCESSING} so a worker that lost its lease cannot overwrite the outcome.
 */
@Repository
public class ProcessingJobLifecycleRepository {

    private static final int MAX_ERROR_LENGTH = 4000;

    private static final String OWNED = " AND worker_id = :workerId AND processing_status = 'PROCESSING'";

    private final JdbcClient jdbc;

    public ProcessingJobLifecycleRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @return true if this worker now owns the job; false for duplicate, stale or not-yet-due events
     */
    @Transactional
    public boolean claim(UUID jobId, int eventAttempt, String workerId, Duration lease) {
        int claimed = jdbc.sql("""
                        UPDATE processing_jobs
                        SET processing_status = 'PROCESSING', attempt_count = attempt_count + 1,
                            started_at = COALESCE(started_at, now()), locked_until = now() + CAST(:lease AS interval),
                            worker_id = :workerId, next_attempt_at = NULL, updated_at = now()
                        WHERE id = :jobId AND processing_status = 'QUEUED' AND attempt_count = :eventAttempt
                          AND (next_attempt_at IS NULL OR next_attempt_at <= now())
                        """)
                .param("lease", interval(lease))
                .param("workerId", workerId)
                .param("jobId", jobId)
                .param("eventAttempt", eventAttempt)
                .update();
        if (claimed == 1) {
            jdbc.sql("""
                            UPDATE source_versions SET status = 'PROCESSING'
                            WHERE id = (SELECT source_version_id FROM processing_jobs WHERE id = :jobId)
                            """)
                    .param("jobId", jobId)
                    .update();
        }
        return claimed == 1;
    }

    public Optional<ProcessingContext> loadContext(UUID jobId) {
        return jdbc.sql("""
                        SELECT pj.attempt_count, pj.processing_stage, sv.id AS source_version_id, sv.source_id,
                               s.workspace_id, sv.storage_key, sv.mime_type, sv.name, sv.size
                        FROM processing_jobs pj
                        JOIN source_versions sv ON sv.id = pj.source_version_id
                        JOIN sources s ON s.id = sv.source_id
                        WHERE pj.id = :jobId
                        """)
                .param("jobId", jobId)
                .query((rs, i) -> new ProcessingContext(
                        jobId,
                        rs.getInt("attempt_count"),
                        rs.getObject("source_version_id", UUID.class),
                        rs.getObject("source_id", UUID.class),
                        rs.getObject("workspace_id", UUID.class),
                        rs.getString("storage_key"),
                        rs.getString("mime_type"),
                        rs.getString("name"),
                        rs.getObject("size", Long.class),
                        ProcessingStage.valueOf(rs.getString("processing_stage"))))
                .optional();
    }

    /**
     * Records the current stage and extends the lease. Returns false if the lease was lost.
     */
    public boolean heartbeat(UUID jobId, String workerId, ProcessingStage stage, Duration lease) {
        return jdbc.sql("""
                        UPDATE processing_jobs
                        SET processing_stage = :stage, locked_until = now() + CAST(:lease AS interval), updated_at = now()
                        WHERE id = :jobId""" + OWNED)
                .param("stage", stage.name())
                .param("lease", interval(lease))
                .param("jobId", jobId)
                .param("workerId", workerId)
                .update() == 1;
    }

    @Transactional
    public boolean complete(UUID jobId, String workerId) {
        UUID sourceVersionId = jdbc.sql("""
                        UPDATE processing_jobs
                        SET processing_status = 'COMPLETED', completed_at = now(), locked_until = NULL,
                            error_message = NULL, last_error_code = NULL, updated_at = now()
                        WHERE id = :jobId""" + OWNED + " RETURNING source_version_id")
                .param("jobId", jobId)
                .param("workerId", workerId)
                .query(UUID.class)
                .optional()
                .orElse(null);
        if (sourceVersionId == null) {
            return false;
        }
        jdbc.sql("UPDATE source_versions SET status = 'READY', failure_reason = NULL WHERE id = :id")
                .param("id", sourceVersionId)
                .update();
        return true;
    }

    /**
     * Puts the job back to QUEUED at its current stage and writes the outbox event for the next attempt
     * in the same statement.
     */
    @Transactional
    public boolean requeue(UUID jobId, String workerId, Duration delay, String errorCode, String errorMessage) {
        return jdbc.sql("""
                        WITH requeued AS (
                            UPDATE processing_jobs
                            SET processing_status = 'QUEUED', next_attempt_at = now() + CAST(:delay AS interval), locked_until = NULL,
                                worker_id = NULL, last_error_code = :errorCode, error_message = :errorMessage,
                                updated_at = now()
                            WHERE id = :jobId""" + OWNED + """

                            RETURNING id, source_version_id, attempt_count, next_attempt_at
                        )
                        """ + ProcessingJobSql.INSERT_QUEUED_OUTBOX_EVENTS)
                .param("delay", interval(delay))
                .param("errorCode", errorCode)
                .param("errorMessage", truncate(errorMessage))
                .param("jobId", jobId)
                .param("workerId", workerId)
                .update() == 1;
    }

    @Transactional
    public boolean fail(UUID jobId, String workerId, String errorCode, String errorMessage) {
        UUID sourceVersionId = jdbc.sql("""
                        UPDATE processing_jobs
                        SET processing_status = 'FAILED', failed_at = now(), locked_until = NULL,
                            last_error_code = :errorCode, error_message = :errorMessage, updated_at = now()
                        WHERE id = :jobId""" + OWNED + " RETURNING source_version_id")
                .param("errorCode", errorCode)
                .param("errorMessage", truncate(errorMessage))
                .param("jobId", jobId)
                .param("workerId", workerId)
                .query(UUID.class)
                .optional()
                .orElse(null);
        if (sourceVersionId == null) {
            return false;
        }
        jdbc.sql("UPDATE source_versions SET status = 'FAILED', failure_reason = :reason WHERE id = :id")
                .param("reason", errorCode)
                .param("id", sourceVersionId)
                .update();
        return true;
    }

    private static String interval(Duration duration) {
        return duration.toMillis() + " milliseconds";
    }

    static String truncate(String message) {
        if (message == null || message.length() <= MAX_ERROR_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_ERROR_LENGTH);
    }
}
