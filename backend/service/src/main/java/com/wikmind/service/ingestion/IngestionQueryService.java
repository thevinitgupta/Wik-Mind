package com.wikmind.service.ingestion;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.common.processing.ProcessingStatus;
import com.wikmind.service.ingestion.dto.IngestionResponses.*;
import com.wikmind.service.workspace.service.WorkspaceAccessValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class IngestionQueryService {
    private final IngestionQueryRepository repository;
    private final WorkspaceAccessValidator access;
    private final int maxAttempts;

    public IngestionQueryService(IngestionQueryRepository repository, WorkspaceAccessValidator access,
                                 @Value("${wikmind.processing.max-attempts:3}") int maxAttempts) {
        this.repository=repository; this.access=access; this.maxAttempts=maxAttempts;
    }
    public Processing processing(UUID ws,UUID source,UUID versionId,UUID user) {
        access.requireSource(ws,source,user);
        Version version=repository.resolveVersion(ws,source,versionId);
        Job raw=repository.job(version.id());
        Job job=raw==null?null:new Job(raw.status(),raw.stage(),raw.attempt(),maxAttempts,raw.startedAt(),raw.completedAt(),
                raw.failedAt(),raw.nextAttemptAt(),raw.errorCode(),raw.errorMessage());
        List<Stage> stages=new ArrayList<>();
        for(ProcessingStage stage:ProcessingStage.values()) stages.add(new Stage(stage.name(), state(stage,job)));
        return new Processing(version,job,stages,repository.counts(ws,version.id()),repository.document(ws,version.id()));
    }
    public ChunkPage chunks(UUID ws,UUID source,UUID versionId,int page,int size,UUID user) {
        if(page<0) throw new IllegalArgumentException("page must be non-negative");
        if(size<1||size>50) throw new IllegalArgumentException("size must be between 1 and 50");
        access.requireSource(ws,source,user); Version v=repository.resolveVersion(ws,source,versionId);
        return repository.chunks(ws,v.id(),page,size);
    }
    public Knowledge knowledge(UUID ws,UUID source,UUID versionId,UUID user) {
        access.requireSource(ws,source,user); Version v=repository.resolveVersion(ws,source,versionId);
        return repository.knowledge(ws,v.id());
    }
    public Insights insights(UUID ws,UUID user) {
        access.requireWorkspace(ws,user);
        List<UUID> versions=repository.latestReadyVersions(ws);
        Counts counts=new Counts(0,0,0,0,0,0,0);
        for(UUID version:versions) counts=counts.plus(repository.counts(ws,version));
        return new Insights(repository.sourceCount(ws),versions.size(),counts.concepts(),counts.entities(),counts.claims(),
                counts.relationships(),counts.chunks());
    }
    private String state(ProcessingStage stage,Job job) {
        if(job==null) return "PENDING";
        if(ProcessingStatus.COMPLETED.name().equals(job.status())) return "DONE";
        int current=ProcessingStage.valueOf(job.stage()).ordinal();
        if(stage.ordinal()<current) return "DONE";
        if(stage.ordinal()>current) return "PENDING";
        return ProcessingStatus.FAILED.name().equals(job.status())?"FAILED":"ACTIVE";
    }
}
