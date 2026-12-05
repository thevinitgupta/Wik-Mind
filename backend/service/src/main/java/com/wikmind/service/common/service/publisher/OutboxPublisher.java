package com.wikmind.service.common.service.publisher;

import com.wikmind.service.common.entity.OutboxEvent;
import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.service.common.service.OutboxStateService;
import com.wikmind.service.common.service.ProcessingJobEventProducer;
import com.wikmind.service.common.utils.JSONUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class OutboxPublisher {
    private final static int PUBLISHING_BATCH_SIZE = 50;
    private final static int RECOVERY_BATCH_SIZE = 100;

    private final OutboxStateService outboxStateService;
    private final ProcessingJobEventProducer processingJobEventProducer;
    private final JSONUtils jsonUtils;

    public OutboxPublisher(OutboxStateService outboxStateService, ProcessingJobEventProducer processingJobEventProducer, JSONUtils jsonUtils) {
        this.outboxStateService = outboxStateService;
        this.processingJobEventProducer = processingJobEventProducer;
        this.jsonUtils = jsonUtils;
    }

    @Scheduled(fixedDelayString = "${wikmind.outbox.publish-interval:2s}")
    public void publishPendingOutboxProcessingJobEvents() {
        List<OutboxEvent> events = outboxStateService.claimProcessingJobEvents(PUBLISHING_BATCH_SIZE);
        for (OutboxEvent outboxEvent : events) {
            ProcessingJobQueuedEvent payload = jsonUtils.jsonToEntity(outboxEvent.getPayload(), ProcessingJobQueuedEvent.class);

            processingJobEventProducer.publish(payload).whenComplete(((sendResult, exception) -> {
                if (exception == null) {
                    outboxStateService.markPublished(outboxEvent.getId());
                } else {
                    outboxStateService.markPublishFailed(outboxEvent.getId(), exception);
                }
            }));
        }
    }

    @Scheduled(fixedDelayString = "${wikmind.outbox.recovery-interval:1m}")
    public void recoverExpiredPublishingEvents() {
        int recovered =
                outboxStateService
                        .recoverExpiredPublishingEvents(RECOVERY_BATCH_SIZE);

        if (recovered > 0) {
            log.info(
                    "Recovered {} expired outbox events",
                    recovered
            );
        }
    }
}

