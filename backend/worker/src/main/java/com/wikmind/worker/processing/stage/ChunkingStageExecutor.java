package com.wikmind.worker.processing.stage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.common.storage.ObjectStorageService;
import com.wikmind.worker.chunking.ChunkingProperties;
import com.wikmind.worker.chunking.SemanticChunker;
import com.wikmind.worker.config.ProcessingProperties;
import com.wikmind.worker.enrichment.ChunkEnrichmentService;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.StageExecutor;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.AI_UNAVAILABLE;
import static com.wikmind.worker.processing.failure.ProcessingErrorCode.STORAGE_UNAVAILABLE;

@Component
public class ChunkingStageExecutor implements StageExecutor {
    private final SemanticChunker chunker;
    private final ChunkingProperties chunkingProperties;
    private final ChunkRepository repository;
    private final ObjectStorageService storage;
    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final ChunkEnrichmentService enrichment;
    private final ProcessingProperties properties;

    public ChunkingStageExecutor(SemanticChunker chunker, ChunkingProperties chunkingProperties,
                                 ChunkRepository repository, ObjectStorageService storage, JdbcClient jdbc,
                                 ObjectMapper objectMapper, ChunkEnrichmentService enrichment,
                                 ProcessingProperties properties) {
        this.chunker = chunker;
        this.chunkingProperties = chunkingProperties;
        this.repository = repository;
        this.storage = storage;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.enrichment = enrichment;
        this.properties = properties;
    }

    @Override
    public ProcessingStage stage() {
        return ProcessingStage.CHUNKING;
    }

    @Override
    public void execute(ProcessingContext context) {
        String strategy = chunkingProperties.getStrategy();
        if (!repository.exists(context.sourceVersionId(), strategy)) {
            String structureKey = jdbc.sql("SELECT structure_key FROM documents WHERE source_version_id = :id")
                    .param("id", context.sourceVersionId()).query(String.class).single();
            StructuredDocumentArtifact artifact;
            try (InputStream stream = storage.download(structureKey).content()) {
                artifact = objectMapper.readValue(stream.readAllBytes(), StructuredDocumentArtifact.class);
            } catch (IOException e) {
                throw new RetryableProcessingException(STORAGE_UNAVAILABLE,
                        "Failed to read structured artifact " + structureKey, e);
            } catch (RuntimeException e) {
                throw new RetryableProcessingException(STORAGE_UNAVAILABLE,
                        "Structured artifact unavailable at " + structureKey, e);
            }
            var chunks = chunker.chunk(context.sourceVersionId(), artifact.toModel());
            repository.insert(repository.documentId(context.sourceVersionId()), context.sourceVersionId(),
                    context.workspaceId(), chunks);
        }

        if (properties.enrichment().enabled()) {
            var result = enrichment.enrich(context.sourceVersionId(), properties.enrichment().maxFailureRatio());
            if (result.failureRatioExceeded()) {
                throw new RetryableProcessingException(AI_UNAVAILABLE,
                        "Chunk enrichment failed for " + result.failed() + " of " + result.processed() + " chunks");
            }
        }
    }
}
