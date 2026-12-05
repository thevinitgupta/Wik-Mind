package com.wikmind.service.source.schedulers;

import com.wikmind.service.source.service.ProcessingJobReconcilliationService;
import com.wikmind.service.source.service.ProcessingJobRecoveryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class ProcessingJobReconciliationScheduler {
    private final ProcessingJobReconcilliationService processingJobReconcilliationService;
    private final ProcessingJobRecoveryService processingJobRecoveryService;

    public ProcessingJobReconciliationScheduler(
            ProcessingJobReconcilliationService processingJobReconcilliationService,
            ProcessingJobRecoveryService processingJobRecoveryService
    ) {
        this.processingJobReconcilliationService = processingJobReconcilliationService;
        this.processingJobRecoveryService = processingJobRecoveryService;
    }

    @Scheduled(fixedDelayString = "${wikmind.processing.recovery-interval:1m}")
    public void recoverExpiredProcessingLeases() {
        processingJobRecoveryService.recoverExpiredLeases();
    }

    @Scheduled(initialDelay = 10, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
    public void addSourceVersionToProcessingJobs(){
        processingJobReconcilliationService.reconcileMissingProcessingJobs();
    }
}
