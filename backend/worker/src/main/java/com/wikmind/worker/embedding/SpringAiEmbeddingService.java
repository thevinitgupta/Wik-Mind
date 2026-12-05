package com.wikmind.worker.embedding;

import com.wikmind.worker.config.AiProperties;
import com.wikmind.worker.config.ProcessingProperties;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class SpringAiEmbeddingService implements EmbeddingService {
    private final EmbeddingModel model;
    private final String modelName;
    private final int batchSize;
    private final int expectedDimensions;

    public SpringAiEmbeddingService(EmbeddingModel model, AiProperties aiProperties,
                                    ProcessingProperties processingProperties) {
        this.model = model;
        this.modelName = aiProperties.tasks().get("embedding").model();
        this.batchSize = Math.max(1, processingProperties.embedding().batchSize());
        this.expectedDimensions = processingProperties.embedding().dimensions();
    }

    public SpringAiEmbeddingService(EmbeddingModel model, String modelName, int batchSize, int expectedDimensions) {
        this.model = model;
        this.modelName = modelName;
        this.batchSize = Math.max(1, batchSize);
        this.expectedDimensions = expectedDimensions;
    }

    @Override
    public List<EmbeddingResult> embed(List<String> texts) {
        List<EmbeddingResult> results = new ArrayList<>(texts.size());
        for (int offset = 0; offset < texts.size(); offset += batchSize) {
            List<String> batch = texts.subList(offset, Math.min(texts.size(), offset + batchSize));
            var response = model.call(new EmbeddingRequest(batch,
                    EmbeddingOptions.builder().model(modelName).dimensions(expectedDimensions).build()));
            List<EmbeddingResult> batchResults = response.getResults().stream()
                    .sorted((left, right) -> Integer.compare(left.getIndex(), right.getIndex()))
                    .map(result -> {
                        float[] vector = result.getOutput();
                        validateDimension(vector);
                        return new EmbeddingResult(vector, modelName, vector.length);
                    })
                    .toList();
            if (batchResults.size() != batch.size()) {
                throw new IllegalStateException("Embedding result count differs from input count");
            }
            results.addAll(batchResults);
        }
        return results;
    }

    public EmbeddingResult probe() {
        return embed(List.of("dimension probe")).getFirst();
    }

    private void validateDimension(float[] vector) {
        if (vector == null || vector.length != expectedDimensions) {
            throw new EmbeddingDimensionMismatchException(expectedDimensions, vector == null ? 0 : vector.length);
        }
    }
}
