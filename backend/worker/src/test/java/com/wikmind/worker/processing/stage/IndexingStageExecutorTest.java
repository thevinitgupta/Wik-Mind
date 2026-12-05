package com.wikmind.worker.processing.stage;

import com.wikmind.worker.embedding.EmbeddingModelRegistry;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class IndexingStageExecutorTest {
    private final IndexingRepository repository = mock(IndexingRepository.class);
    private final EmbeddingModelRegistry registry = mock(EmbeddingModelRegistry.class);
    private final UUID sourceVersionId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();
    private final IndexingStageExecutor executor = new IndexingStageExecutor(repository, registry);
    private final ProcessingContext context = new ProcessingContext(UUID.randomUUID(), 1, sourceVersionId,
            UUID.randomUUID(), UUID.randomUUID(), "key", "text/plain", "doc.txt", 10L,
            com.wikmind.common.processing.ProcessingStage.INDEXING);

    @Test
    void updatesFtsThenCompletesOnlyWhenAllCheckpointsExist() {
        when(registry.resolve()).thenReturn(new EmbeddingModelRegistry.RegisteredModel(
                modelId, "ollama", "model", 768));
        when(repository.consistency(sourceVersionId, modelId))
                .thenReturn(new IndexingRepository.Consistency(2, 2, 2, 2));

        executor.execute(context);

        var order = inOrder(repository);
        order.verify(repository).updateSearchVectors(sourceVersionId);
        order.verify(repository).consistency(sourceVersionId, modelId);
    }

    @Test
    void rejectsIncompleteDerivedData() {
        when(registry.resolve()).thenReturn(new EmbeddingModelRegistry.RegisteredModel(
                modelId, "ollama", "model", 768));
        when(repository.consistency(sourceVersionId, modelId))
                .thenReturn(new IndexingRepository.Consistency(2, 2, 1, 2));

        assertThatThrownBy(() -> executor.execute(context))
                .isInstanceOf(NonRetryableProcessingException.class)
                .extracting("errorCode")
                .isEqualTo(ProcessingErrorCode.PIPELINE_INCONSISTENCY);
    }
}
