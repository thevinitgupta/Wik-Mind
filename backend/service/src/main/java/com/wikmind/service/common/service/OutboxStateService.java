package com.wikmind.service.common.service;

import com.wikmind.service.common.entity.OutboxEvent;
import com.wikmind.common.outbox.OutboxEventType;
import com.wikmind.common.outbox.OutboxStatus;
import com.wikmind.service.common.repository.OutboxEventRepository;
import com.wikmind.service.common.service.publisher.OutboxRetryBackoff;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OutboxStateService {
    private static final int LOCKED_LEASE_DURATION_SECONDS = 120;
    private final OutboxEventRepository outboxEventRepository;
    private final OutboxRetryBackoff retryBackoff;

    public OutboxStateService(
            OutboxEventRepository outboxEventRepository,
            @Value("${wikmind.outbox.retry.initial-delay:5s}") Duration initialDelay,
            @Value("${wikmind.outbox.retry.max-delay:15m}") Duration maxDelay
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.retryBackoff = new OutboxRetryBackoff(initialDelay, maxDelay);
    }

    @Transactional
    public List<OutboxEvent> claimProcessingJobEvents(int batchSize) {
        List<OutboxEvent> events = outboxEventRepository.findPendingProcessingJobEvents(OutboxEventType.PROCESSING_JOB_QUEUED, OutboxStatus.PENDING, batchSize);

        Instant lockedUntil = Instant.now().plusSeconds(LOCKED_LEASE_DURATION_SECONDS);

        events.forEach(outboxEvent -> {
            outboxEvent.markPublishing(lockedUntil);
        });
        return events;
    }

    @Transactional
    public void markPublished(UUID eventId) {

        OutboxEvent event = outboxEventRepository.findById(eventId).orElseThrow();
        event.markPublished(Instant.now());
    }

    @Transactional
    public void markPublishFailed(UUID eventId, Throwable exception) {

        OutboxEvent event = outboxEventRepository.findById(eventId).orElseThrow();

        event.markPublishFailed(exception.getMessage(), calculateNextAttemptAt(event));
    }

    @Transactional
    public int recoverExpiredPublishingEvents(int batchSize) {
        return outboxEventRepository.recoverExpiredPublishingEvents(batchSize);
    }

    private Instant calculateNextAttemptAt(OutboxEvent event) {
        return Instant.now().plus(retryBackoff.delayFor(event.getAttemptCount()));
    }
}
