package com.wikmind.worker.storage;

import java.nio.file.Path;

/**
 * A source object spooled to a local temp file. The file is deleted when the owning
 * {@link com.wikmind.worker.processing.ProcessingContext} closes.
 */
public record SourceDocument(
        Path file,
        long size,
        String mimeType,
        String originalName
) {
}
