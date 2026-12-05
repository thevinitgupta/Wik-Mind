package com.wikmind.worker.embedding;

import com.pgvector.PGvector;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class EmbeddingRepository {
    private final JdbcClient client;
    private final JdbcTemplate template;

    public EmbeddingRepository(JdbcClient client, JdbcTemplate template) {
        this.client = client;
        this.template = template;
    }

    public List<PendingChunk> pending(UUID sourceVersionId, UUID modelId) {
        return client.sql("""
                        SELECT c.id, c.source_version_id, c.workspace_id, c.content_hash,
                               c.section_path, c.summary, c.content
                        FROM document_chunks c
                        WHERE c.source_version_id = :sourceVersionId
                          AND NOT EXISTS (
                              SELECT 1 FROM chunk_embeddings e
                              WHERE e.chunk_id = c.id AND e.embedding_model_id = :modelId
                          )
                        ORDER BY c.chunk_index
                        """)
                .param("sourceVersionId", sourceVersionId)
                .param("modelId", modelId)
                .query((rs, row) -> new PendingChunk(
                        rs.getObject("id", UUID.class),
                        rs.getObject("source_version_id", UUID.class),
                        rs.getObject("workspace_id", UUID.class),
                        rs.getString("content_hash"),
                        List.of((String[]) rs.getArray("section_path").getArray()),
                        rs.getString("summary"),
                        rs.getString("content")))
                .list();
    }

    public Optional<float[]> reusableVector(String contentHash, UUID modelId) {
        return client.sql("""
                        SELECT embedding::text
                        FROM chunk_embeddings
                        WHERE content_hash = :contentHash AND embedding_model_id = :modelId
                        ORDER BY created_at LIMIT 1
                        """)
                .param("contentHash", contentHash)
                .param("modelId", modelId)
                .query(String.class)
                .optional()
                .map(EmbeddingRepository::parseVector);
    }

    @Transactional
    public void insertBatch(List<PersistedEmbedding> embeddings) {
        template.batchUpdate("""
                        INSERT INTO chunk_embeddings(chunk_id, embedding_model_id, source_version_id, workspace_id,
                                                     content_hash, embedding, dimensions)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (chunk_id, embedding_model_id) DO NOTHING
                        """,
                embeddings,
                100,
                (statement, value) -> {
                    statement.setObject(1, value.chunkId());
                    statement.setObject(2, value.modelId());
                    statement.setObject(3, value.sourceVersionId());
                    statement.setObject(4, value.workspaceId());
                    statement.setString(5, value.contentHash());
                    statement.setObject(6, new PGvector(value.vector()));
                    statement.setInt(7, value.dimensions());
                });
    }

    public record PendingChunk(UUID id, UUID sourceVersionId, UUID workspaceId, String contentHash,
                               List<String> sectionPath, String summary, String content) {
    }

    public record PersistedEmbedding(UUID chunkId, UUID modelId, UUID sourceVersionId, UUID workspaceId,
                                     String contentHash, float[] vector, int dimensions) {
    }

    private static float[] parseVector(String value) {
        try {
            return new PGvector(value).toArray();
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Invalid vector stored in chunk_embeddings", e);
        }
    }
}
