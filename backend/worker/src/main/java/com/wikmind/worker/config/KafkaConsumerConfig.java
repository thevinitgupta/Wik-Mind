package com.wikmind.worker.config;

import com.wikmind.common.event.ProcessingJobQueuedEvent;
import com.wikmind.common.kafka.KafkaTopics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.util.backoff.FixedBackOff;
import com.wikmind.worker.observability.PipelineMetrics;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class KafkaConsumerConfig {

    public static final String PROCESSING_JOB_CONTAINER_FACTORY = "processingJobListenerContainerFactory";

    @Bean
    public ConsumerFactory<String, ProcessingJobQueuedEvent> processingJobConsumerFactory(
            KafkaProperties kafkaProperties,
            ProcessingProperties processingProperties
    ) {
        return new DefaultKafkaConsumerFactory<>(consumerProperties(kafkaProperties, processingProperties));
    }

    @Bean(PROCESSING_JOB_CONTAINER_FACTORY)
    public ConcurrentKafkaListenerContainerFactory<String, ProcessingJobQueuedEvent> processingJobListenerContainerFactory(
            ConsumerFactory<String, ProcessingJobQueuedEvent> processingJobConsumerFactory,
            DefaultErrorHandler processingJobErrorHandler,
            ProcessingProperties processingProperties
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, ProcessingJobQueuedEvent>();
        factory.setConsumerFactory(processingJobConsumerFactory);
        factory.setConcurrency(processingProperties.consumer().concurrency());
        factory.setCommonErrorHandler(processingJobErrorHandler);
        // Offsets are committed only after the processor has persisted the job outcome.
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }

    @Bean
    public KafkaTemplate<Object, Object> deadLetterKafkaTemplate(KafkaProperties kafkaProperties) {
        Map<String, Object> properties = new HashMap<>(kafkaProperties.buildProducerProperties());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        // Poison messages arrive as raw bytes; records that failed in the listener arrive as the deserialized event.
        Map<Class<?>, org.apache.kafka.common.serialization.Serializer<?>> valueSerializers = new LinkedHashMap<>();
        valueSerializers.put(byte[].class, new ByteArraySerializer());
        valueSerializers.put(ProcessingJobQueuedEvent.class, new JacksonJsonSerializer<>().noTypeInfo());

        var producerFactory = new DefaultKafkaProducerFactory<Object, Object>(
                properties,
                null,
                new DelegatingByTypeSerializer(valueSerializers)
        );
        return new KafkaTemplate<>(producerFactory);
    }

    @Bean
    public DefaultErrorHandler processingJobErrorHandler(
            KafkaTemplate<Object, Object> deadLetterKafkaTemplate,
            ProcessingProperties processingProperties,
            PipelineMetrics metrics
    ) {
        var recoverer = new DeadLetterPublishingRecoverer(deadLetterKafkaTemplate, KafkaConsumerConfig::deadLetterDestination);

        var consumer = processingProperties.consumer();
        var backOff = new FixedBackOff(
                consumer.deliveryBackoff().toMillis(),
                Math.max(0, consumer.deliveryAttempts() - 1)
        );

        // DeserializationException and friends are already non-retryable by default.
        var errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.setRetryListeners((record, exception, deliveryAttempt) -> {
            if (deliveryAttempt >= consumer.deliveryAttempts()) metrics.job("dlq", null);
        });
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        return errorHandler;
    }

    static Map<String, Object> consumerProperties(
            KafkaProperties kafkaProperties,
            ProcessingProperties processingProperties
    ) {
        Map<String, Object> properties = new HashMap<>(kafkaProperties.buildConsumerProperties());

        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        properties.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JacksonJsonDeserializer.class);
        properties.put(JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false);
        properties.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, ProcessingJobQueuedEvent.class.getName());
        properties.put(JacksonJsonDeserializer.TRUSTED_PACKAGES, ProcessingJobQueuedEvent.class.getPackageName());

        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        properties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1);
        properties.put(
                ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG,
                (int) processingProperties.consumer().maxPollInterval().toMillis()
        );
        return properties;
    }

    /**
     * The DLT has fewer partitions than the source topic, so let the producer choose the partition.
     */
    public static TopicPartition deadLetterDestination(ConsumerRecord<?, ?> record, Exception exception) {
        return new TopicPartition(KafkaTopics.PROCESSING_JOBS_DLT, -1);
    }
}
