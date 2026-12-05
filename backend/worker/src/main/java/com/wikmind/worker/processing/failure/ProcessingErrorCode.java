package com.wikmind.worker.processing.failure;

/**
 * Stable error codes persisted in processing_jobs.last_error_code.
 */
public enum ProcessingErrorCode {
    UNSUPPORTED_CONTENT_TYPE,
    SOURCE_OBJECT_MISSING,
    SOURCE_SIZE_MISMATCH,
    CORRUPT_DOCUMENT,
    NO_EXTRACTABLE_TEXT,
    EMBEDDING_DIMENSION_MISMATCH,
    STORAGE_UNAVAILABLE,
    AI_UNAVAILABLE,
    PIPELINE_INCONSISTENCY,
    UNEXPECTED_ERROR
}
