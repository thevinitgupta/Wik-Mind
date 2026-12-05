package com.wikmind.worker.enrichment;

import com.wikmind.worker.ai.AiResultCache;
import com.wikmind.worker.ai.AiTaskClient;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChunkEnrichmentServiceTest {

    @Test
    void repairsMalformedFirstResult() {
        AiTaskClient client = mock(AiTaskClient.class);
        AiResultCache cache = mock(AiResultCache.class);
        EnrichmentChunkRepository repository = mock(EnrichmentChunkRepository.class);
        var invalid = new ChunkEnrichment("", List.of(), List.of());
        var valid = new ChunkEnrichment("A useful summary", List.of("java"), List.of());
        when(client.model("enrichment")).thenReturn("llama3.1");
        when(client.call(eq("enrichment"), any(), any(), eq(ChunkEnrichment.class)))
                .thenReturn(invalid, valid);
        when(cache.get(any(), eq(ChunkEnrichment.class))).thenReturn(Optional.empty());

        var chunk = chunk();
        var service = service(client, cache, repository);
        assertThat(service.enrich(chunk)).isEqualTo(valid);
        verify(client, times(2)).call(eq("enrichment"), any(), any(), eq(ChunkEnrichment.class));
        verify(repository).succeeded(chunk, valid, "llama3.1", "enrichment-v1");
    }

    @Test
    void usesCachedResultWithoutCallingModel() {
        AiTaskClient client = mock(AiTaskClient.class);
        AiResultCache cache = mock(AiResultCache.class);
        EnrichmentChunkRepository repository = mock(EnrichmentChunkRepository.class);
        var expected = new ChunkEnrichment("Cached summary", List.of("cache"), List.of());
        when(client.model("enrichment")).thenReturn("llama3.1");
        when(cache.get(any(), eq(ChunkEnrichment.class))).thenReturn(Optional.of(expected));

        var chunk = chunk();
        assertThat(service(client, cache, repository).enrich(chunk)).isEqualTo(expected);
        verify(client).model("enrichment");
        verify(client, never()).call(any(), any(), any(), any());
        verify(cache, never()).put(any(), any(), any(), any(), any());
    }

    @Test
    void reportsFailureRatioExceededAndMarksEachFailedChunk() {
        AiTaskClient client = mock(AiTaskClient.class);
        AiResultCache cache = mock(AiResultCache.class);
        EnrichmentChunkRepository repository = mock(EnrichmentChunkRepository.class);
        var one = chunk();
        var two = chunk();
        when(repository.pending(any())).thenReturn(List.of(one, two));
        when(client.model("enrichment")).thenReturn("llama3.1");
        when(cache.get(any(), eq(ChunkEnrichment.class))).thenReturn(Optional.empty());
        when(client.call(eq("enrichment"), any(), any(), eq(ChunkEnrichment.class))).thenThrow(new IllegalStateException("bad"));

        var result = service(client, cache, repository).enrich(UUID.randomUUID(), 0.2);
        assertThat(result).isEqualTo(new ChunkEnrichmentService.EnrichmentBatchResult(2, 2, true));
        verify(repository).failed(one.id());
        verify(repository).failed(two.id());
    }

    private static ChunkEnrichmentService service(AiTaskClient client, AiResultCache cache,
                                                  EnrichmentChunkRepository repository) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            return new ChunkEnrichmentService(client, cache, repository, factory.getValidator());
        }
    }

    private static EnrichmentChunkRepository.EnrichmentChunk chunk() {
        return new EnrichmentChunkRepository.EnrichmentChunk(UUID.randomUUID(), "a".repeat(64), "Chunk content");
    }
}
