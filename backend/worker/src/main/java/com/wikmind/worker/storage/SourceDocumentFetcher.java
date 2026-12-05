package com.wikmind.worker.storage;

import com.wikmind.common.storage.ObjectStorageService;
import com.wikmind.common.storage.dto.StorageDownload;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.SOURCE_OBJECT_MISSING;
import static com.wikmind.worker.processing.failure.ProcessingErrorCode.SOURCE_SIZE_MISMATCH;
import static com.wikmind.worker.processing.failure.ProcessingErrorCode.STORAGE_UNAVAILABLE;

/**
 * Downloads the source object once into a temp file so extractors get random access and the S3 stream
 * isn't held open while parsing.
 */
@Component
public class SourceDocumentFetcher {

    private final ObjectStorageService storage;

    public SourceDocumentFetcher(ObjectStorageService storage) {
        this.storage = storage;
    }

    public SourceDocument fetch(ProcessingContext context) {
        String key = context.storageKey();
        if (key == null || key.isBlank()) {
            throw new NonRetryableProcessingException(SOURCE_OBJECT_MISSING, "Source version has no storage key");
        }

        Path file = createTempFile();
        context.register(() -> Files.deleteIfExists(file));

        long bytes;
        try (InputStream content = openDownload(key).content()) {
            bytes = Files.copy(content, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | UncheckedIOException e) {
            throw new RetryableProcessingException(STORAGE_UNAVAILABLE, "Failed to download " + key, e);
        }

        if (context.size() != null && context.size() != bytes) {
            throw new NonRetryableProcessingException(SOURCE_SIZE_MISMATCH,
                    "Expected " + context.size() + " bytes for " + key + " but downloaded " + bytes);
        }
        return new SourceDocument(file, bytes, context.mimeType(), context.originalName());
    }

    private StorageDownload openDownload(String key) {
        try {
            return storage.download(key);
        } catch (NoSuchKeyException e) {
            throw new NonRetryableProcessingException(SOURCE_OBJECT_MISSING, "Source object not found: " + key, e);
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                throw new NonRetryableProcessingException(SOURCE_OBJECT_MISSING, "Source object not found: " + key, e);
            }
            throw new RetryableProcessingException(STORAGE_UNAVAILABLE, "Storage error for " + key, e);
        } catch (RuntimeException e) {
            throw new RetryableProcessingException(STORAGE_UNAVAILABLE, "Storage unavailable for " + key, e);
        }
    }

    private static Path createTempFile() {
        try {
            return Files.createTempFile("wikmind-source-", ".bin");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
