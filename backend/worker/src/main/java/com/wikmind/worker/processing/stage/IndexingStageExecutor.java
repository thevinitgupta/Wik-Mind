package com.wikmind.worker.processing.stage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.worker.embedding.EmbeddingModelRegistry;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.StageExecutor;
import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import org.springframework.stereotype.Component;

@Component
public class IndexingStageExecutor implements StageExecutor {
    private final IndexingRepository repository;
    private final EmbeddingModelRegistry models;

    public IndexingStageExecutor(IndexingRepository repository, EmbeddingModelRegistry models) {
        this.repository = repository;
        this.models = models;
    }

    @Override
    public ProcessingStage stage() {
        return ProcessingStage.INDEXING;
    }

    @Override
    public void execute(ProcessingContext context) {
        repository.updateSearchVectors(context.sourceVersionId());
        var consistency = repository.consistency(context.sourceVersionId(), models.resolve().id());
        if (!consistency.valid()) {
            throw new NonRetryableProcessingException(ProcessingErrorCode.PIPELINE_INCONSISTENCY,
                    "Incomplete derived data before indexing for " + context.sourceVersionId()
                            + ": " + consistency);
        }
    }
}
