package com.wikmind.service.source.service;

import com.wikmind.service.common.service.OutboxService;
import com.wikmind.service.source.entity.ProcessingJob;
import com.wikmind.service.source.entity.SourceVersion;
import com.wikmind.service.source.repository.ProcessingJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProcessingJobService {

    private final ProcessingJobRepository processingJobRepository;
    private final OutboxService outboxService;

    public ProcessingJobService(ProcessingJobRepository processingJobRepository, OutboxService outboxService) {
        this.processingJobRepository = processingJobRepository;
        this.outboxService = outboxService;
    }

    /**
     * Persists the job and its outbox event atomically (transactional outbox).
     * Joins the caller's transaction on the upload path.
     */
    @Transactional
    public ProcessingJob queue(SourceVersion sourceVersion) {
        ProcessingJob job = ProcessingJob.queued(sourceVersion);
        ProcessingJob savedJob = processingJobRepository.save(job);
        outboxService.queueProcessingJobOutboxEvent(savedJob);
        return savedJob;
    }
}
