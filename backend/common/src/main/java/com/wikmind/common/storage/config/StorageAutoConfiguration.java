package com.wikmind.common.storage.config;

import com.wikmind.common.storage.ObjectStorageService;
import com.wikmind.common.storage.S3ObjectService;
import com.wikmind.common.storage.StoragePathGeneratorService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

/**
 * Shared S3-compatible (SeaweedFS) storage wiring for the service and the worker.
 */
@AutoConfiguration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "storage", name = "endpoint")
    public S3Client s3Client(StorageProperties storageProperties) {
        return S3Client.builder()
                .endpointOverride(URI.create(storageProperties.getEndpoint()))
                .region(Region.of(storageProperties.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(
                                storageProperties.getAccessKey(),
                                storageProperties.getSecretKey()
                        )
                ))
                .forcePathStyle(true)
                .build();
    }

    @Bean
    @ConditionalOnMissingBean(ObjectStorageService.class)
    @ConditionalOnProperty(prefix = "storage", name = "endpoint")
    public ObjectStorageService objectStorageService(S3Client s3Client, StorageProperties storageProperties) {
        return new S3ObjectService(s3Client, storageProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    public StoragePathGeneratorService storagePathGeneratorService() {
        return new StoragePathGeneratorService();
    }
}
