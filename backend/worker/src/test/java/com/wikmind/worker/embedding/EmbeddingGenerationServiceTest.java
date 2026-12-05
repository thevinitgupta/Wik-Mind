package com.wikmind.worker.embedding;

import com.wikmind.worker.config.ProcessingProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmbeddingGenerationServiceTest {
    @Test
    void skipsExistingAndReusesMatchingContentHashBeforeEmbedding() {
        EmbeddingModelRegistry registry = mock(EmbeddingModelRegistry.class);
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        EmbeddingRepository repository = mock(EmbeddingRepository.class);
        var model = new EmbeddingModelRegistry.RegisteredModel(UUID.randomUUID(), "ollama", "nomic", 3);
        var reusedChunk = chunk("same");
        var freshChunk = chunk("fresh");
        when(registry.resolve()).thenReturn(model);
        when(repository.pending(any(), eq(model.id()))).thenReturn(List.of(reusedChunk, freshChunk));
        when(repository.reusableVector("same", model.id())).thenReturn(Optional.of(new float[]{1, 2, 3}));
        when(repository.reusableVector("fresh", model.id())).thenReturn(Optional.empty());
        when(embeddingService.embed(any())).thenReturn(List.of(
                new EmbeddingResult(new float[]{4, 5, 6}, "nomic", 3)));

        var result = service(registry, embeddingService, repository).generate(UUID.randomUUID());

        assertThat(result).isEqualTo(new EmbeddingGenerationService.EmbeddingGenerationResult(2, 1, 1));
        verify(embeddingService).embed(List.of("search_document: Section / Detail\nSummary\nFresh content"));
        verify(repository).insertBatch(argThat(values -> values.size() == 2));
    }

    private static EmbeddingGenerationService service(EmbeddingModelRegistry registry,
                                                       EmbeddingService embeddingService,
                                                       EmbeddingRepository repository) {
        var properties = new ProcessingProperties(
                new ProcessingProperties.Consumer(3, java.time.Duration.ofMinutes(30), 3, java.time.Duration.ofSeconds(5)),
                3, new ProcessingProperties.Backoff(java.time.Duration.ofSeconds(30), 4,
                java.time.Duration.ofMinutes(30)), java.time.Duration.ofMinutes(10), 20,
                new ProcessingProperties.Enrichment(true, .2),
                new ProcessingProperties.Knowledge(true, .2),
                new ProcessingProperties.Embedding(32, 3, "search_document: "));
        return new EmbeddingGenerationService(registry, embeddingService, repository, properties);
    }

    private static EmbeddingRepository.PendingChunk chunk(String hash) {
        return new EmbeddingRepository.PendingChunk(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                hash, List.of("Section", "Detail"), "Summary", "Fresh content");
    }
}
