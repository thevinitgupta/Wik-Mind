package com.wikmind.worker.processing.stage;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class IndexingRepository {
    private final JdbcClient jdbc;

    public IndexingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int updateSearchVectors(UUID sourceVersionId) {
        return jdbc.sql("""
                        UPDATE document_chunks
                        SET search_vector =
                            setweight(to_tsvector('english', coalesce(array_to_string(section_path, ' '), '')), 'A') ||
                            setweight(to_tsvector('english', coalesce(summary, '') || ' ' ||
                                     coalesce(array_to_string(keywords, ' '), '')), 'B') ||
                            setweight(to_tsvector('english', content), 'C')
                        WHERE source_version_id = :sourceVersionId
                        """)
                .param("sourceVersionId", sourceVersionId).update();
    }

    public Consistency consistency(UUID sourceVersionId, UUID modelId) {
        return jdbc.sql("""
                        SELECT count(*) AS chunks,
                               count(*) FILTER (WHERE c.search_vector IS NOT NULL) AS indexed,
                               count(*) FILTER (
                                   WHERE EXISTS (SELECT 1 FROM chunk_embeddings e
                                       WHERE e.chunk_id = c.id AND e.embedding_model_id = :modelId)
                               ) AS embedded,
                               count(*) FILTER (WHERE c.knowledge_extracted_at IS NOT NULL) AS knowledge_complete
                        FROM document_chunks c
                        WHERE c.source_version_id = :sourceVersionId
                        """)
                .param("sourceVersionId", sourceVersionId).param("modelId", modelId)
                .query((rs, row) -> new Consistency(
                        rs.getInt("chunks"), rs.getInt("indexed"), rs.getInt("embedded"),
                        rs.getInt("knowledge_complete")))
                .single();
    }

    public record Consistency(int chunks, int indexed, int embedded, int knowledgeComplete) {
        public boolean valid() {
            return chunks > 0 && chunks == indexed && chunks == embedded && chunks == knowledgeComplete;
        }
    }
}
