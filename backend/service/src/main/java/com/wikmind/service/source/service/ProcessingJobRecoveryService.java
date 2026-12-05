package com.wikmind.service.source.service;

import com.wikmind.common.processing.ProcessingJobSql;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recovers jobs whose worker lease expired (worker crash, lost lease): requeue through the outbox
 * while attempts remain, otherwise fail the job and its source version.
 */
@Service
@Slf4j
public class ProcessingJobRecoveryService {

    static final String LEASE_EXPIRED = "LEASE_EXPIRED";

    private static final String REQUEUE_EXPIRED = """
            WITH expired AS (
                SELECT id FROM processing_jobs
                WHERE processing_status = 'PROCESSING' AND locked_until < now() AND attempt_count < :maxAttempts
                ORDER BY locked_until
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            ), requeued AS (
                UPDATE processing_jobs pj
                SET processing_status = 'QUEUED', next_attempt_at = now(), locked_until = NULL, worker_id = NULL,
                    last_error_code = :errorCode, error_message = 'Worker lease expired', updated_at = now()
                FROM expired WHERE pj.id = expired.id
                RETURNING pj.id, pj.source_version_id, pj.attempt_count, pj.next_attempt_at
            )
            """ + ProcessingJobSql.INSERT_QUEUED_OUTBOX_EVENTS;

    private static final String FAIL_EXHAUSTED = """
            WITH expired AS (
                SELECT id FROM processing_jobs
                WHERE processing_status = 'PROCESSING' AND locked_until < now() AND attempt_count >= :maxAttempts
                ORDER BY locked_until
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            ), failed AS (
                UPDATE processing_jobs pj
                SET processing_status = 'FAILED', failed_at = now(), locked_until = NULL, worker_id = NULL,
                    last_error_code = :errorCode, error_message = 'Worker lease expired; attempts exhausted',
                    updated_at = now()
                FROM expired WHERE pj.id = expired.id
                RETURNING pj.source_version_id
            )
            UPDATE source_versions sv
            SET status = 'FAILED', failure_reason = 'Processing attempts exhausted'
            FROM failed WHERE sv.id = failed.source_version_id
            """;

    private final JdbcClient jdbcClient;
    private final int maxAttempts;
    private final int batchSize;

    public ProcessingJobRecoveryService(
            JdbcClient jdbcClient,
            @Value("${wikmind.processing.max-attempts:3}") int maxAttempts,
            @Value("${wikmind.processing.recovery-batch-size:50}") int batchSize
    ) {
        this.jdbcClient = jdbcClient;
        this.maxAttempts = maxAttempts;
        this.batchSize = batchSize;
    }

    @Transactional
    public void recoverExpiredLeases() {
        int requeued = run(REQUEUE_EXPIRED);
        int failed = run(FAIL_EXHAUSTED);
        if (requeued > 0 || failed > 0) {
            log.warn("Recovered expired processing leases: requeued={}, failed={}", requeued, failed);
        }
    }

    private int run(String sql) {
        return jdbcClient.sql(sql)
                .param("maxAttempts", maxAttempts)
                .param("batchSize", batchSize)
                .param("errorCode", LEASE_EXPIRED)
                .update();
    }
}
