package com.wikmind.worker.embedding;

import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.observability.PipelineMetrics;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@Service
public class EmbeddingGenerationService {
    private final EmbeddingModelRegistry registry;
    private final EmbeddingService embeddingService;
    private final EmbeddingRepository repository;
    private final ProcessingProperties properties;
    private final PipelineMetrics metrics;

    public EmbeddingGenerationService(EmbeddingModelRegistry registry, EmbeddingService embeddingService,
                                      EmbeddingRepository repository, ProcessingProperties properties) {
        this(registry, embeddingService, repository, properties,
                new PipelineMetrics(new SimpleMeterRegistry()));
    }

    public EmbeddingGenerationService(EmbeddingModelRegistry registry, EmbeddingService embeddingService,
                                      EmbeddingRepository repository, ProcessingProperties properties,
                                      PipelineMetrics metrics) {
        this.registry = registry;
        this.embeddingService = embeddingService;
        this.repository = repository;
        this.properties = properties;
        this.metrics = metrics;
    }

    public EmbeddingGenerationResult generate(UUID sourceVersionId) {
        var model = registry.resolve();
        List<EmbeddingRepository.PendingChunk> pending = repository.pending(sourceVersionId, model.id());
        List<EmbeddingRepository.PersistedEmbedding> persisted = new ArrayList<>();
        List<EmbeddingRepository.PendingChunk> toEmbed = new ArrayList<>();
        int reused = 0;

        for (var chunk : pending) {
            var reusable = repository.reusableVector(chunk.contentHash(), model.id());
            if (reusable.isPresent()) {
                persisted.add(toPersisted(chunk, model, reusable.get()));
                reused++;
            } else {
                toEmbed.add(chunk);
            }
        }

        List<String> inputs = toEmbed.stream().map(this::input).toList();
        List<EmbeddingResult> generated = embeddingService.embed(inputs);
        metrics.embeddingBatch(inputs.size());
        if (generated.size() != toEmbed.size()) {
            throw new IllegalStateException("Embedding service result count differs from chunk count");
        }
        for (int index = 0; index < toEmbed.size(); index++) {
            var result = generated.get(index);
            if (result.dimensions() != model.dimensions() || result.vector().length != model.dimensions()) {
                throw new EmbeddingDimensionMismatchException(model.dimensions(), result.vector().length);
            }
            persisted.add(toPersisted(toEmbed.get(index), model, result.vector()));
        }
        repository.insertBatch(persisted);
        return new EmbeddingGenerationResult(pending.size(), generated.size(), reused);
    }

    String input(EmbeddingRepository.PendingChunk chunk) {
        String context = chunk.sectionPath().isEmpty() ? "" : String.join(" / ", chunk.sectionPath()) + "\n";
        String summary = chunk.summary() == null || chunk.summary().isBlank() ? "" : chunk.summary() + "\n";
        return properties.embedding().documentPrefix() + context + summary + chunk.content();
    }

    private static EmbeddingRepository.PersistedEmbedding toPersisted(
            EmbeddingRepository.PendingChunk chunk, EmbeddingModelRegistry.RegisteredModel model, float[] vector) {
        return new EmbeddingRepository.PersistedEmbedding(chunk.id(), model.id(), chunk.sourceVersionId(),
                chunk.workspaceId(), chunk.contentHash(), vector, model.dimensions());
    }

    public record EmbeddingGenerationResult(int pending, int generated, int reused) {
    }
}
