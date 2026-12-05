package com.wikmind.worker.processing;

import com.wikmind.common.processing.ProcessingStage;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

/**
 * Per-job state shared by stage executors. Resources registered here (temp files etc.) are released when
 * the job attempt ends.
 */
public final class ProcessingContext implements AutoCloseable {

    private final UUID jobId;
    private final int attempt;
    private final UUID sourceVersionId;
    private final UUID sourceId;
    private final UUID workspaceId;
    private final String storageKey;
    private final String mimeType;
    private final String originalName;
    private final Long size;
    private final ProcessingStage startStage;
    private final Deque<Closeable> resources = new ArrayDeque<>();

    public ProcessingContext(UUID jobId, int attempt, UUID sourceVersionId, UUID sourceId, UUID workspaceId,
                             String storageKey, String mimeType, String originalName, Long size,
                             ProcessingStage startStage) {
        this.jobId = jobId;
        this.attempt = attempt;
        this.sourceVersionId = sourceVersionId;
        this.sourceId = sourceId;
        this.workspaceId = workspaceId;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.originalName = originalName;
        this.size = size;
        this.startStage = startStage;
    }

    public UUID jobId() { return jobId; }
    public int attempt() { return attempt; }
    public UUID sourceVersionId() { return sourceVersionId; }
    public UUID sourceId() { return sourceId; }
    public UUID workspaceId() { return workspaceId; }
    public String storageKey() { return storageKey; }
    public String mimeType() { return mimeType; }
    public String originalName() { return originalName; }
    public Long size() { return size; }
    public ProcessingStage startStage() { return startStage; }

    public <T extends Closeable> T register(T resource) {
        resources.push(resource);
        return resource;
    }

    @Override
    public void close() {
        while (!resources.isEmpty()) {
            try {
                resources.pop().close();
            } catch (IOException | RuntimeException ignored) {
                // Best-effort cleanup; never mask the job outcome.
            }
        }
    }
}
