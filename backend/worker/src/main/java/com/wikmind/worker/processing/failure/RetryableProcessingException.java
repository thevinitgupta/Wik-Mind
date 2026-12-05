package com.wikmind.worker.processing.failure;

/**
 * Transient failure (storage/AI/DB unavailable, timeouts); the job is requeued while attempts remain.
 */
public final class RetryableProcessingException extends ProcessingException {

    public RetryableProcessingException(ProcessingErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }

    public RetryableProcessingException(ProcessingErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    @Override
    public boolean retryable() {
        return true;
    }
}
