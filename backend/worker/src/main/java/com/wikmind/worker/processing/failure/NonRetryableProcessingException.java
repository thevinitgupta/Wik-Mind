package com.wikmind.worker.processing.failure;

/**
 * Permanent failure (bad input, unsupported content); the job fails immediately.
 */
public final class NonRetryableProcessingException extends ProcessingException {

    public NonRetryableProcessingException(ProcessingErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }

    public NonRetryableProcessingException(ProcessingErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    @Override
    public boolean retryable() {
        return false;
    }
}
