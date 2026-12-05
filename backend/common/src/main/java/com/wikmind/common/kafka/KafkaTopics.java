package com.wikmind.common.kafka;

public final class KafkaTopics {

    public static final String PROCESSING_JOBS = "wikmind.processing.jobs";

    public static final String PROCESSING_JOBS_DLT = PROCESSING_JOBS + ".DLT";

    private KafkaTopics() {
    }
}
