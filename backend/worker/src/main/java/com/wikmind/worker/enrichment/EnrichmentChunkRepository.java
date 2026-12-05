package com.wikmind.worker.enrichment;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class EnrichmentChunkRepository {
    private final JdbcClient jdbc;

    public EnrichmentChunkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<EnrichmentChunk> pending(UUID sourceVersionId) {
        return jdbc.sql("""
                        SELECT id, content_hash, content, chunk_type
                        FROM document_chunks
                        WHERE source_version_id = :sourceVersionId
                          AND (enrichment_status IN ('PENDING', 'FAILED') OR enriched_at IS NULL)
                        ORDER BY chunk_index
                        """)
                .param("sourceVersionId", sourceVersionId)
                .query((rs, row) -> new EnrichmentChunk(
                        rs.getObject("id", UUID.class),
                        rs.getString("content_hash"),
                        rs.getString("content")))
                .list();
    }

    public int total(UUID sourceVersionId) {
        return jdbc.sql("SELECT count(*) FROM document_chunks WHERE source_version_id = :sourceVersionId")
                .param("sourceVersionId", sourceVersionId).query(Integer.class).single();
    }

    public void succeeded(EnrichmentChunk chunk, ChunkEnrichment enrichment, String model, String promptVersion) {
        jdbc.sql("""
                        UPDATE document_chunks
                        SET summary = :summary, keywords = CAST(:keywords AS text[]),
                            hypothetical_questions = CAST(:questions AS jsonb),
                            enrichment_status = 'COMPLETED', enrichment_model = :model,
                            enrichment_prompt_version = :promptVersion, enriched_at = now()
                        WHERE id = :chunkId
                        """)
                .param("summary", enrichment.summary())
                .param("keywords", toPostgresArray(enrichment.keywords()))
                .param("questions", JsonArrays.asJson(enrichment.hypotheticalQuestions()))
                .param("model", model)
                .param("promptVersion", promptVersion)
                .param("chunkId", chunk.id())
                .update();
    }

    public void failed(UUID chunkId) {
        jdbc.sql("UPDATE document_chunks SET enrichment_status = 'FAILED', enriched_at = now() WHERE id = :id")
                .param("id", chunkId)
                .update();
    }

    private static String toPostgresArray(List<String> values) {
        return "{" + String.join(",", values.stream().map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"").toList()) + "}";
    }

    public record EnrichmentChunk(UUID id, String contentHash, String content) {
    }
}
