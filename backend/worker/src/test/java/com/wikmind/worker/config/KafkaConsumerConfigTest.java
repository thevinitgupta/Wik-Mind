package com.wikmind.worker.config;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.common.kafka.KafkaTopics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.kafka.support.serializer.SerializationUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConsumerConfigTest {

    private final ProcessingProperties properties = new ProcessingProperties(
            new ProcessingProperties.Consumer(3, Duration.ofMinutes(30), 3, Duration.ofSeconds(5)),
            3, new ProcessingProperties.Backoff(Duration.ofSeconds(30), 4, Duration.ofMinutes(30)), Duration.ofMinutes(10), 20);

    @Test
    void deserializesServicePayloadWithoutTypeHeaders() {
        var event = new ProcessingJobQueuedEvent(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 2);
        var headers = new RecordHeaders();
        byte[] payload;
        // Same serializer setup as the service producer.
        try (var serializer = new JacksonJsonSerializer<ProcessingJobQueuedEvent>().noTypeInfo()) {
            payload = serializer.serialize(KafkaTopics.PROCESSING_JOBS, headers, event);
        }

        try (var deserializer = configuredDeserializer()) {
            Object value = deserializer.deserialize(KafkaTopics.PROCESSING_JOBS, headers, payload);
            assertThat(value).isEqualTo(event);
        }
    }

    @Test
    void malformedPayloadBecomesDeserializationFailureInsteadOfThrowing() {
        var headers = new RecordHeaders();

        try (var deserializer = configuredDeserializer()) {
            Object value = deserializer.deserialize(
                    KafkaTopics.PROCESSING_JOBS, headers, "not-json".getBytes(StandardCharsets.UTF_8));

            assertThat(value).isNull();
            assertThat(headers.lastHeader(SerializationUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER)).isNotNull();
        }
    }

    @Test
    void usesManualRecordLevelCommitsAndSingleRecordPolls() {
        var config = KafkaConsumerConfig.consumerProperties(new KafkaProperties(), properties);

        assertThat(config)
                .containsEntry("enable.auto.commit", false)
                .containsEntry("max.poll.records", 1)
                .containsEntry("max.poll.interval.ms", 1_800_000);
    }

    @Test
    void deadLetterDestinationLetsProducerPickPartition() {
        var record = new ConsumerRecord<>(KafkaTopics.PROCESSING_JOBS, 2, 10L, "key", "value");

        var destination = KafkaConsumerConfig.deadLetterDestination(record, new RuntimeException());

        assertThat(destination.topic()).isEqualTo(KafkaTopics.PROCESSING_JOBS_DLT);
        assertThat(destination.partition()).isNegative();
    }

    private ErrorHandlingDeserializer<Object> configuredDeserializer() {
        var deserializer = new ErrorHandlingDeserializer<Object>();
        deserializer.configure(KafkaConsumerConfig.consumerProperties(new KafkaProperties(), properties), false);
        return deserializer;
    }
}
