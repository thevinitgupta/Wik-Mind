package com.wikmind.worker.processing.stage;

import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.embedding.EmbeddingGenerationService;
import com.wikmind.worker.knowledge.KnowledgeChunkRepository;
import com.wikmind.worker.knowledge.KnowledgeExtractionService;
import com.wikmind.worker.processing.ProcessingContext;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.mockito.Mockito.*;

class StageExecutorDelegationTest {
    private final ProcessingContext context = new ProcessingContext(UUID.randomUUID(), 1, UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID(), "key", "text/plain", "doc.txt", 10L,
            com.wikmind.common.processing.ProcessingStage.EXTRACTION);

    @Test
    void embeddingStageDelegatesBySourceVersion() {
        EmbeddingGenerationService service = mock(EmbeddingGenerationService.class);

        new EmbeddingStageExecutor(service).execute(context);

        verify(service).generate(context.sourceVersionId());
    }

    @Test
    void disabledKnowledgeMarksPendingChunksCompleteWithoutAi() {
        KnowledgeExtractionService service = mock(KnowledgeExtractionService.class);
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        ProcessingProperties properties = new ProcessingProperties(
                new ProcessingProperties.Consumer(3, Duration.ofMinutes(30), 3, Duration.ofSeconds(5)),
                3, new ProcessingProperties.Backoff(Duration.ofSeconds(30), 4, Duration.ofMinutes(30)),
                Duration.ofMinutes(10), 20,
                new ProcessingProperties.Enrichment(true, 0.2),
                new ProcessingProperties.Knowledge(false, 0.2),
                new ProcessingProperties.Embedding(32, 768, "prefix:"));

        new KnowledgeStageExecutor(service, repository, properties).execute(context);

        verify(repository).skipPending(context.sourceVersionId());
        verifyNoInteractions(service);
    }
}
