package com.wikmind.worker.storage;

import com.wikmind.common.storage.S3ObjectService;
import com.wikmind.common.storage.config.StorageProperties;
import com.wikmind.common.storage.dto.StorageUpload;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class S3RoundTripIT {
    @Container
    static final GenericContainer<?> S3 = new GenericContainer<>("chrislusf/seaweedfs:4.05")
            .withCopyFileToContainer(MountableFile.forClasspathResource("seaweedfs/s3.json"),
                    "/etc/seaweedfs/s3.json")
            .withCommand("mini", "-dir=/data", "-s3.port=8333", "-s3.config=/etc/seaweedfs/s3.json")
            .withExposedPorts(8333);

    @Test
    void uploadsAndDownloadsTheSameObject() throws Exception {
        StorageProperties properties = new StorageProperties();
        properties.setEndpoint("http://localhost:" + S3.getMappedPort(8333));
        properties.setRegion("us-east-1");
        properties.setAccessKey("wikmind");
        properties.setSecretKey("wikmind-secret");
        properties.setBucket("wikmind-it");
        S3Client client = S3Client.builder()
                .endpointOverride(URI.create(properties.getEndpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("wikmind", "wikmind-secret")))
                .forcePathStyle(true)
                .build();
        client.createBucket(CreateBucketRequest.builder().bucket(properties.getBucket()).build());

        var service = new S3ObjectService(client, properties);
        byte[] expected = "ingestion smoke".getBytes(StandardCharsets.UTF_8);
        service.upload(new StorageUpload("smoke/document.txt", new ByteArrayInputStream(expected),
                (long) expected.length, "text/plain"));

        var downloaded = service.download("smoke/document.txt");
        assertThat(downloaded.content().readAllBytes()).isEqualTo(expected);
        downloaded.content().close();
    }
}
