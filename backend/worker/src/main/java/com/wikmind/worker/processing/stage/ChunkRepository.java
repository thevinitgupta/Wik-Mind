package com.wikmind.worker.processing.stage;

import com.wikmind.worker.chunking.DocumentChunk;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.List;
import java.util.UUID;

@Repository
public class ChunkRepository {
    private final JdbcClient jdbc;
    private final JdbcTemplate template;

    public ChunkRepository(JdbcClient jdbc, JdbcTemplate template) {
        this.jdbc = jdbc;
        this.template = template;
    }

    public boolean exists(UUID sourceVersionId, String strategy) {
        return jdbc.sql("""
                        SELECT 1 FROM document_chunks
                        WHERE source_version_id = :sourceVersionId AND chunking_strategy = :strategy
                        LIMIT 1
                        """)
                .param("sourceVersionId", sourceVersionId).param("strategy", strategy)
                .query(Integer.class).optional().isPresent();
    }

    public UUID documentId(UUID sourceVersionId) {
        return jdbc.sql("SELECT id FROM documents WHERE source_version_id = :id")
                .param("id", sourceVersionId).query(UUID.class).single();
    }

    @Transactional
    public void insert(UUID documentId, UUID sourceVersionId, UUID workspaceId, List<DocumentChunk> chunks) {
        template.batchUpdate("""
                        INSERT INTO document_chunks(id, document_id, source_version_id, workspace_id, chunking_strategy,
                            chunk_index, chunk_type, section_path, content, content_hash, token_count,
                            page_start, page_end, char_start, char_end)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (source_version_id, chunking_strategy, chunk_index) DO NOTHING
                        """, chunks, 100, (statement, chunk) -> {
            statement.setObject(1, chunk.id());
            statement.setObject(2, documentId);
            statement.setObject(3, sourceVersionId);
            statement.setObject(4, workspaceId);
            statement.setString(5, chunk.strategy());
            statement.setInt(6, chunk.chunkIndex());
            statement.setString(7, chunk.chunkType().name());
            statement.setArray(8, statement.getConnection().createArrayOf("text", chunk.sectionPath().toArray()));
            statement.setString(9, chunk.content());
            statement.setString(10, chunk.contentHash());
            statement.setInt(11, chunk.tokenCount());
            statement.setInt(12, chunk.pageStart());
            statement.setInt(13, chunk.pageEnd());
            statement.setInt(14, chunk.charStart());
            statement.setInt(15, chunk.charEnd());
        });
    }
}
