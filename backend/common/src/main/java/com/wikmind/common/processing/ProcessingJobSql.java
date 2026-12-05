package com.wikmind.common.processing;

/**
 * SQL shared by the worker (retry) and the service (lease recovery) so that both requeue paths
 * produce identical outbox rows in the same statement as the job update.
 */
public final class ProcessingJobSql {

    /**
     * Append to a CTE named {@code requeued(id, source_version_id, attempt_count, next_attempt_at)}.
     * The payload matches {@link com.wikmind.common.event.ProcessingJobQueuedEvent}.
     */
    public static final String INSERT_QUEUED_OUTBOX_EVENTS = """
            INSERT INTO outbox_events (id, event_type, aggregate_type, aggregate_id, payload,
                                       status, attempt_count, created_at, next_attempt_at)
            SELECT e.event_id, 'PROCESSING_JOB_QUEUED', 'PROCESSING_JOB', e.id,
                   jsonb_build_object(
                       'eventId', e.event_id,
                       'processingJobId', e.id,
                       'sourceVersionId', e.source_version_id,
                       'sourceId', sv.source_id,
                       'workspaceId', s.workspace_id,
                       'attempt', e.attempt_count),
                   'PENDING', 0, now(), e.next_attempt_at
            FROM (SELECT gen_random_uuid() AS event_id, r.* FROM requeued r) e
            JOIN source_versions sv ON sv.id = e.source_version_id
            JOIN sources s ON s.id = sv.source_id
            """;

    private ProcessingJobSql() {
    }
}
