package com.wikmind.worker.embedding;

public class EmbeddingDimensionMismatchException extends RuntimeException {
    public static final String CODE = "EMBEDDING_DIMENSION_MISMATCH";

    public EmbeddingDimensionMismatchException(int expected, int actual) {
        super(CODE + ": expected " + expected + " dimensions but received " + actual);
    }
}
