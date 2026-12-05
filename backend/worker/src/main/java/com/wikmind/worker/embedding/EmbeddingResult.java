package com.wikmind.worker.embedding;

public record EmbeddingResult(float[] vector, String model, int dimensions) {
}
