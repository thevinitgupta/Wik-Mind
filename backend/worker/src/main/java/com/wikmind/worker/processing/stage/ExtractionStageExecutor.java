package com.wikmind.worker.processing.stage;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.common.storage.ObjectStorageService;
import com.wikmind.common.storage.StoragePathGeneratorService;
import com.wikmind.common.storage.dto.StorageUpload;
import com.wikmind.worker.extraction.DocumentExtractorRegistry;
import com.wikmind.worker.normalization.DocumentNormalizer;
import com.wikmind.worker.normalization.DocumentStructureDetector;
import com.wikmind.worker.normalization.model.StructuredDocument;
import com.wikmind.worker.processing.ProcessingContext;
import com.wikmind.worker.processing.StageExecutor;
import com.wikmind.worker.processing.failure.RetryableProcessingException;
import com.wikmind.worker.storage.SourceDocumentFetcher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.STORAGE_UNAVAILABLE;

@Component
public class ExtractionStageExecutor implements StageExecutor {
    private final SourceDocumentFetcher fetcher;
    private final DocumentExtractorRegistry extractors;
    private final DocumentNormalizer normalizer;
    private final DocumentStructureDetector structureDetector;
    private final ObjectStorageService storage;
    private final StoragePathGeneratorService paths;
    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public ExtractionStageExecutor(SourceDocumentFetcher fetcher, DocumentExtractorRegistry extractors,
                                   DocumentNormalizer normalizer, DocumentStructureDetector structureDetector,
                                   ObjectStorageService storage, StoragePathGeneratorService paths,
                                   JdbcClient jdbc, ObjectMapper objectMapper) {
        this.fetcher = fetcher;
        this.extractors = extractors;
        this.normalizer = normalizer;
        this.structureDetector = structureDetector;
        this.storage = storage;
        this.paths = paths;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public ProcessingStage stage() {
        return ProcessingStage.EXTRACTION;
    }

    @Override
    public void execute(ProcessingContext context) {
        if (documentExists(context.sourceVersionId())) return;

        var extracted = extractors.extract(fetcher.fetch(context));
        var normalized = normalizer.normalize(extracted);
        StructuredDocument detected = structureDetector.detect(normalized);
        Map<String, Object> metadata = new HashMap<>(detected.metadata());
        metadata.put("warnings", extracted.warnings());
        StructuredDocument structured = new StructuredDocument(detected.title(), detected.sections(), metadata);
        byte[] json = objectMapper.writeValueAsBytes(StructuredDocumentArtifact.from(structured));
        String structureKey = paths.derived(context.workspaceId(), context.sourceVersionId(), "structured-v1.json");
        try {
            storage.upload(new StorageUpload(structureKey, new ByteArrayInputStream(json), (long) json.length,
                    "application/json"));
        } catch (RuntimeException e) {
            throw new RetryableProcessingException(STORAGE_UNAVAILABLE,
                    "Failed to upload structured document artifact " + structureKey, e);
        }

        jdbc.sql("""
                        INSERT INTO documents(id, source_version_id, workspace_id, title, content_type, page_count,
                                              char_count, structure_key, parser, parser_version, metadata)
                        VALUES (:id, :sourceVersionId, :workspaceId, :title, :contentType, :pageCount, :charCount,
                                :structureKey, :parser, :parserVersion, CAST(:metadata AS jsonb))
                        ON CONFLICT (source_version_id) DO NOTHING
                        """)
                .param("id", UUID.randomUUID()).param("sourceVersionId", context.sourceVersionId())
                .param("workspaceId", context.workspaceId()).param("title", structured.title())
                .param("contentType", extracted.contentType()).param("pageCount", extracted.pageCount())
                .param("charCount", normalized.text().length()).param("structureKey", structureKey)
                .param("parser", stringMetadata(extracted.metadata(), "parser", "unknown"))
                .param("parserVersion", stringMetadata(extracted.metadata(), "parserVersion", "unknown"))
                .param("metadata", objectMapper.writeValueAsString(structured.metadata()))
                .update();
    }

    private boolean documentExists(UUID sourceVersionId) {
        return jdbc.sql("SELECT 1 FROM documents WHERE source_version_id = :id")
                .param("id", sourceVersionId).query(Integer.class).optional().isPresent();
    }

    private static String stringMetadata(java.util.Map<String, Object> metadata, String key, String fallback) {
        return java.util.Objects.toString(metadata.get(key), fallback);
    }
}
