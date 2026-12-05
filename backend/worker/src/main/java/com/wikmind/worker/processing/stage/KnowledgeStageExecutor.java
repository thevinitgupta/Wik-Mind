package com.wikmind.worker.processing.stage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.knowledge.KnowledgeChunkRepository;
import com.wikmind.worker.knowledge.KnowledgeExtractionService;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.StageExecutor;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import org.springframework.stereotype.Component;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.AI_UNAVAILABLE;

@Component
public class KnowledgeStageExecutor implements StageExecutor {
    private final KnowledgeExtractionService knowledge;
    private final KnowledgeChunkRepository repository;
    private final ProcessingProperties properties;

    public KnowledgeStageExecutor(KnowledgeExtractionService knowledge, KnowledgeChunkRepository repository,
                                  ProcessingProperties properties) {
        this.knowledge = knowledge;
        this.repository = repository;
        this.properties = properties;
    }

    @Override
    public ProcessingStage stage() {
        return ProcessingStage.KNOWLEDGE_GRAPH;
    }

    @Override
    public void execute(ProcessingContext context) {
        if (!properties.knowledge().enabled()) {
            repository.skipPending(context.sourceVersionId());
            return;
        }
        var result = knowledge.extract(context.sourceVersionId(), properties.knowledge().maxFailureRatio());
        if (result.failureRatioExceeded()) {
            throw new RetryableProcessingException(AI_UNAVAILABLE,
                    "Knowledge extraction failed for " + result.failed() + " of " + result.processed() + " chunks");
        }
    }
}
