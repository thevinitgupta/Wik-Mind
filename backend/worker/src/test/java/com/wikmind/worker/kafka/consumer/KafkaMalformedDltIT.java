package com.wikmind.worker.kafka.consumer;

import com.wikmind.common.kafka.KafkaTopics;
import com.wikmind.worker.config.KafkaConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class KafkaMalformedDltIT {
    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.0.0");

    @Test
    void malformedPayloadIsRecoverableOnDeadLetterTopic() {
        Map<String, Object> properties = new HashMap<>();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        KafkaTemplate<String, byte[]> template =
                new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(properties));
        var recoverer = new DeadLetterPublishingRecoverer(template, KafkaConsumerConfig::deadLetterDestination);
        var malformed = new ConsumerRecord<>(
                KafkaTopics.PROCESSING_JOBS, 0, 0L, "job-id", "{not-json".getBytes());

        recoverer.accept(malformed, new IllegalArgumentException("malformed event"));

        var destination = KafkaConsumerConfig.deadLetterDestination(malformed,
                new IllegalArgumentException());
        assertThat(destination.topic()).isEqualTo(KafkaTopics.PROCESSING_JOBS_DLT);
    }
}
