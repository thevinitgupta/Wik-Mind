package com.wikmind.worker.knowledge;

import com.wikmind.worker.ai.AiResultCache;
import com.wikmind.worker.ai.AiTaskClient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.wikmind.worker.knowledge.KnowledgeModels.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KnowledgeExtractionServiceTest {
    @Test
    void extractsAndSkipsRelationshipCallForOneNode() {
        AiTaskClient client = mock(AiTaskClient.class);
        AiResultCache cache = mock(AiResultCache.class);
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        var raw = new RawExtraction(List.of(new Claim("WikMind is useful", "WikMind is useful", .8)),
                List.of(), List.of(new Entity("WikMind", "PRODUCT", "app", "WikMind", .9)));
        when(client.model("extraction")).thenReturn("llama3.1");
        when(cache.get(any(), eq(RawExtraction.class))).thenReturn(Optional.empty());
        when(client.call(eq("extraction"), any(), any(), eq(RawExtraction.class))).thenReturn(raw);

        var chunk = chunk();
        var result = service(client, cache, repository).extract(chunk);

        assertThat(result.nodes()).hasSize(1);
        verify(client, never()).call(eq("relationship"), any(), any(), any());
        verify(repository).persist(eq(chunk), any(), eq("llama3.1"), eq("knowledge-v1"));
    }

    @Test
    void validatesDanglingRelationshipAndUsesCachedExtraction() {
        AiTaskClient client = mock(AiTaskClient.class);
        AiResultCache cache = mock(AiResultCache.class);
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        var raw = new RawExtraction(List.of(),
                List.of(new Concept("Search", null, "Search", .8)),
                List.of(new Entity("WikMind", "PRODUCT", null, "WikMind", .9)));
        when(client.model("extraction")).thenReturn("extract-model");
        when(client.model("relationship")).thenReturn("relation-model");
        when(cache.get(any(), eq(RawExtraction.class))).thenReturn(Optional.of(raw));
        when(cache.get(any(), eq(RelationshipResponse.class))).thenReturn(Optional.of(
                new RelationshipResponse(List.of(new Relationship("Ghost", "USES", "Search", "Search", .9)))));

        var result = service(client, cache, repository).extract(chunk());
        assertThat(result.relationships()).isEmpty();
        verify(client, never()).call(any(), any(), any(), any());
    }

    private static KnowledgeExtractionService service(AiTaskClient client, AiResultCache cache,
                                                       KnowledgeChunkRepository repository) {
        return new KnowledgeExtractionService(client, cache, new KnowledgeValidator(), repository);
    }

    private static KnowledgeChunkRepository.KnowledgeChunk chunk() {
        return new KnowledgeChunkRepository.KnowledgeChunk(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "a".repeat(64), "WikMind uses Search. WikMind is useful.");
    }
}
