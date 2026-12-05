package com.wikmind.worker.knowledge;

import com.wikmind.worker.ai.*;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.wikmind.worker.knowledge.KnowledgeModels.*;

@Service
public class KnowledgeExtractionService {
    public static final String EXTRACTION_TASK = "extraction";
    public static final String RELATIONSHIP_TASK = "relationship";
    public static final String PROMPT_VERSION = "knowledge-v1";

    private final AiTaskClient client;
    private final AiResultCache cache;
    private final KnowledgeValidator validator;
    private final KnowledgeChunkRepository repository;

    public KnowledgeExtractionService(AiTaskClient client, AiResultCache cache, KnowledgeValidator validator,
                                      KnowledgeChunkRepository repository) {
        this.client = client;
        this.cache = cache;
        this.validator = validator;
        this.repository = repository;
    }

    public ExtractionBatchResult extract(UUID sourceVersionId, double maxFailureRatio) {
        List<KnowledgeChunkRepository.KnowledgeChunk> chunks = repository.pending(sourceVersionId);
        int failures = 0;
        for (var chunk : chunks) {
            try {
                extract(chunk);
            } catch (RuntimeException e) {
                failures++;
            }
        }
        int total = Math.max(repository.total(sourceVersionId), chunks.size());
        double ratio = total == 0 ? 0 : (double) failures / total;
        return new ExtractionBatchResult(chunks.size(), failures, ratio > maxFailureRatio);
    }

    public ValidKnowledge extract(KnowledgeChunkRepository.KnowledgeChunk chunk) {
        String model = client.model(EXTRACTION_TASK);
        String extractionKey = AiResultCacheKey.forContent(EXTRACTION_TASK, model, PROMPT_VERSION, chunk.contentHash());
        RawExtraction extraction = cache.get(extractionKey, RawExtraction.class)
                .orElseGet(() -> {
                    RawExtraction value = client.call(EXTRACTION_TASK,
                            PromptTemplates.load("prompts/knowledge/extraction-v1.st"), chunk.content(), RawExtraction.class);
                    cache.put(extractionKey, EXTRACTION_TASK, model, PROMPT_VERSION, value);
                    return value;
                });
        RelationshipResponse relationships = relationships(chunk, extraction);
        ValidKnowledge validated = validator.validate(chunk.content(), extraction, relationships);
        repository.persist(chunk, validated, model, PROMPT_VERSION);
        return validated;
    }

    private RelationshipResponse relationships(KnowledgeChunkRepository.KnowledgeChunk chunk, RawExtraction extraction) {
        if (extraction.entities().size() + extraction.concepts().size() < 2) {
            return new RelationshipResponse(List.of());
        }
        String model = client.model(RELATIONSHIP_TASK);
        String key = AiResultCacheKey.forContent(RELATIONSHIP_TASK, model, PROMPT_VERSION, chunk.contentHash());
        Optional<RelationshipResponse> cached = cache.get(key, RelationshipResponse.class);
        return cached.orElseGet(() -> {
            String names = extraction.entities().stream().map(Entity::name).toList() + " / " +
                    extraction.concepts().stream().map(Concept::name).toList();
            RelationshipResponse result = client.call(RELATIONSHIP_TASK,
                    PromptTemplates.load("prompts/knowledge/relationship-v1.st"),
                    "Allowed nodes: " + names + "\nChunk:\n" + chunk.content(), RelationshipResponse.class);
            cache.put(key, RELATIONSHIP_TASK, model, PROMPT_VERSION, result);
            return result;
        });
    }

    public record ExtractionBatchResult(int processed, int failed, boolean failureRatioExceeded) {
    }
}
