package com.wikmind.worker.enrichment;

import com.wikmind.worker.ai.AiResultCache;
import com.wikmind.worker.ai.AiResultCacheKey;
import com.wikmind.worker.ai.AiTaskClient;
import com.wikmind.worker.ai.PromptTemplates;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ChunkEnrichmentService {
    public static final String TASK = "enrichment";
    public static final String PROMPT_VERSION = "enrichment-v1";

    private final AiTaskClient client;
    private final AiResultCache cache;
    private final EnrichmentChunkRepository repository;
    private final Validator validator;

    public ChunkEnrichmentService(AiTaskClient client, AiResultCache cache,
                                  EnrichmentChunkRepository repository, Validator validator) {
        this.client = client;
        this.cache = cache;
        this.repository = repository;
        this.validator = validator;
    }

    public EnrichmentBatchResult enrich(UUID sourceVersionId, double maxFailureRatio) {
        List<EnrichmentChunkRepository.EnrichmentChunk> chunks = repository.pending(sourceVersionId);
        int failures = 0;
        for (var chunk : chunks) {
            try {
                enrich(chunk);
            } catch (RuntimeException e) {
                failures++;
                repository.failed(chunk.id());
            }
        }
        int total = Math.max(repository.total(sourceVersionId), chunks.size());
        double ratio = total == 0 ? 0 : (double) failures / total;
        return new EnrichmentBatchResult(chunks.size(), failures, ratio > maxFailureRatio);
    }

    @Transactional
    public ChunkEnrichment enrich(EnrichmentChunkRepository.EnrichmentChunk chunk) {
        String model = client.model(TASK);
        String key = AiResultCacheKey.forContent(TASK, model, PROMPT_VERSION, chunk.contentHash());
        ChunkEnrichment result = cache.get(key, ChunkEnrichment.class)
                .orElseGet(() -> generate(chunk.content(), model, key));
        validate(result);
        repository.succeeded(chunk, result, model, PROMPT_VERSION);
        return result;
    }

    private ChunkEnrichment generate(String content, String model, String key) {
        ChunkEnrichment result;
        try {
            result = call(content);
            validate(result);
        } catch (RuntimeException first) {
            result = client.call(TASK, PromptTemplates.load("prompts/enrichment/repair-v1.st"),
                    "Repair the result into the required JSON shape for this text:\n" + content, ChunkEnrichment.class);
            validate(result);
        }
        cache.put(key, TASK, model, PROMPT_VERSION, result);
        return result;
    }

    private ChunkEnrichment call(String content) {
        return client.call(TASK, PromptTemplates.load("prompts/enrichment/v1.st"), content, ChunkEnrichment.class);
    }

    private void validate(ChunkEnrichment result) {
        if (result == null) {
            throw new IllegalArgumentException("AI returned no enrichment");
        }
        var violations = validator.validate(result);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException("Invalid enrichment: " + violations.stream()
                    .map(ConstraintViolation::getMessage).toList());
        }
    }

    public record EnrichmentBatchResult(int processed, int failed, boolean failureRatioExceeded) {
    }
}
