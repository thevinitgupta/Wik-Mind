package com.wikmind.worker.storage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.common.storage.ObjectStorageService;
import com.wikmind.common.storage.dto.StorageDownload;
import com.wikmind.common.storage.dto.StorageMetadata;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import com.wikmind.worker.processing.failure.ProcessingException;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SourceDocumentFetcherTest {

    private static final String KEY = "workspaces/w/sources/s/original.txt";
    private static final byte[] CONTENT = "hello".getBytes(StandardCharsets.UTF_8);

    private final ObjectStorageService storage = mock(ObjectStorageService.class);
    private final SourceDocumentFetcher fetcher = new SourceDocumentFetcher(storage);

    @Test
    void spoolsToTempFileAndDeletesItOnClose() throws Exception {
        givenDownload();
        var context = context(KEY, (long) CONTENT.length);

        SourceDocument document = fetcher.fetch(context);

        assertThat(Files.readAllBytes(document.file())).isEqualTo(CONTENT);
        assertThat(document.mimeType()).isEqualTo("text/plain");
        context.close();
        assertThat(document.file()).doesNotExist();
    }

    @Test
    void missingObjectOrKeyIsPermanent() {
        when(storage.download(KEY)).thenThrow(NoSuchKeyException.builder().message("nope").build());

        assertFailure(context(KEY, 5L), NonRetryableProcessingException.class, ProcessingErrorCode.SOURCE_OBJECT_MISSING);
        assertFailure(context(null, 5L), NonRetryableProcessingException.class, ProcessingErrorCode.SOURCE_OBJECT_MISSING);
    }

    @Test
    void connectivityFailureIsRetryable() {
        when(storage.download(KEY)).thenThrow(SdkClientException.create("connection refused"));

        assertFailure(context(KEY, 5L), RetryableProcessingException.class, ProcessingErrorCode.STORAGE_UNAVAILABLE);
    }

    @Test
    void sizeMismatchFailsAndStillCleansUp() {
        givenDownload();
        var context = context(KEY, 999L);

        assertFailure(context, NonRetryableProcessingException.class, ProcessingErrorCode.SOURCE_SIZE_MISMATCH);
        context.close();
    }

    private void givenDownload() {
        when(storage.download(KEY)).thenReturn(new StorageDownload(
                new ByteArrayInputStream(CONTENT),
                new StorageMetadata(KEY, CONTENT.length, "text/plain", "etag", Instant.now())));
    }

    private void assertFailure(ProcessingContext context, Class<? extends ProcessingException> type, ProcessingErrorCode code) {
        assertThatThrownBy(() -> fetcher.fetch(context))
                .isInstanceOf(type)
                .satisfies(e -> assertThat(((ProcessingException) e).errorCode()).isEqualTo(code));
    }

    private static ProcessingContext context(String key, Long size) {
        return new ProcessingContext(UUID.randomUUID(), 1, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                key, "text/plain", "notes.txt", size, ProcessingStage.EXTRACTION);
    }
}
