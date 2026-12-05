package com.wikmind.worker.processing.stage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.worker.embedding.EmbeddingGenerationService;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.StageExecutor;
import org.springframework.stereotype.Component;

@Component
public class EmbeddingStageExecutor implements StageExecutor {
    private final EmbeddingGenerationService embedding;

    public EmbeddingStageExecutor(EmbeddingGenerationService embedding) {
        this.embedding = embedding;
    }

    @Override
    public ProcessingStage stage() {
        return ProcessingStage.EMBEDDING;
    }

    @Override
    public void execute(ProcessingContext context) {
        embedding.generate(context.sourceVersionId());
    }
}
