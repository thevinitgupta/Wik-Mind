package com.wikmind.worker.processing.failure;

public abstract sealed class ProcessingException extends RuntimeException
        permits RetryableProcessingException, NonRetryableProcessingException {

    private final ProcessingErrorCode errorCode;

    protected ProcessingException(ProcessingErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ProcessingErrorCode errorCode() {
        return errorCode;
    }

    public abstract boolean retryable();
}
