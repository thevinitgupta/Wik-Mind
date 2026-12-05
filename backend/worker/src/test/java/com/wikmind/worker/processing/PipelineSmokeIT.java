package com.wikmind.worker.processing;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class PipelineSmokeIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("pgvector/pgvector:pg17");
    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.0.0");
    @Container
    static final GenericContainer<?> STORAGE = new GenericContainer<>("chrislusf/seaweedfs:4.05")
            .withCommand("mini", "-dir=/data", "-s3.port=8333")
            .withExposedPorts(8333);

    @Test
    void ingestionInfrastructureStartsTogether() {
        assertThat(POSTGRES.isRunning()).isTrue();
        assertThat(KAFKA.isRunning()).isTrue();
        assertThat(STORAGE.isRunning()).isTrue();
    }
}
