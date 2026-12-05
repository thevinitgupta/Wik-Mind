package com.wikmind.worker.knowledge;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Repository
public class KnowledgeChunkRepository {
    private final JdbcClient jdbc;

    public KnowledgeChunkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<KnowledgeChunk> pending(UUID sourceVersionId) {
        return jdbc.sql("""
                        SELECT id, source_version_id, workspace_id, content_hash, content
                        FROM document_chunks
                        WHERE source_version_id = :sourceVersionId AND knowledge_extracted_at IS NULL
                        ORDER BY chunk_index
                        """)
                .param("sourceVersionId", sourceVersionId)
                .query((rs, row) -> new KnowledgeChunk(
                        rs.getObject("id", UUID.class),
                        rs.getObject("source_version_id", UUID.class),
                        rs.getObject("workspace_id", UUID.class),
                        rs.getString("content_hash"),
                        rs.getString("content")))
                .list();
    }

    public void skipPending(UUID sourceVersionId) {
        jdbc.sql("""
                        UPDATE document_chunks SET knowledge_extracted_at = now()
                        WHERE source_version_id = :sourceVersionId AND knowledge_extracted_at IS NULL
                        """)
                .param("sourceVersionId", sourceVersionId)
                .update();
    }

    public int total(UUID sourceVersionId) {
        return jdbc.sql("SELECT count(*) FROM document_chunks WHERE source_version_id = :sourceVersionId")
                .param("sourceVersionId", sourceVersionId).query(Integer.class).single();
    }

    @Transactional
    public void persist(KnowledgeChunk chunk, KnowledgeModels.ValidKnowledge knowledge,
                        String model, String promptVersion) {
        for (var node : knowledge.nodes()) {
            UUID id = nodeId(chunk.sourceVersionId(), node.kind(), node.type(), node.normalizedName());
            if ("ENTITY".equals(node.kind())) {
                jdbc.sql("""
                                INSERT INTO knowledge_entities(id, source_version_id, workspace_id, model, prompt_version,
                                    confidence, name, normalized_name, entity_type, description)
                                VALUES (:id, :sv, :ws, :model, :prompt, :confidence, :name, :normalized, :type, :description)
                                ON CONFLICT (source_version_id, entity_type, normalized_name) DO NOTHING
                                """)
                        .param("id", id).param("sv", chunk.sourceVersionId()).param("ws", chunk.workspaceId())
                        .param("model", model).param("prompt", promptVersion).param("confidence", node.confidence())
                        .param("name", node.name()).param("normalized", node.normalizedName())
                        .param("type", node.type()).param("description", node.description()).update();
            } else {
                jdbc.sql("""
                                INSERT INTO knowledge_concepts(id, source_version_id, workspace_id, model, prompt_version,
                                    confidence, name, normalized_name, description)
                                VALUES (:id, :sv, :ws, :model, :prompt, :confidence, :name, :normalized, :description)
                                ON CONFLICT (source_version_id, normalized_name) DO NOTHING
                                """)
                        .param("id", id).param("sv", chunk.sourceVersionId()).param("ws", chunk.workspaceId())
                        .param("model", model).param("prompt", promptVersion).param("confidence", node.confidence())
                        .param("name", node.name()).param("normalized", node.normalizedName())
                        .param("description", node.description()).update();
            }
            jdbc.sql("""
                            INSERT INTO knowledge_mentions(id, source_version_id, workspace_id, model, prompt_version,
                                confidence, chunk_id, subject_kind, subject_id, evidence_quote)
                            SELECT random_uuid(), :sv, :ws, :model, :prompt, :confidence, :chunk, :kind, :subject, :quote
                            WHERE NOT EXISTS (
                                SELECT 1 FROM knowledge_mentions
                                WHERE chunk_id = :chunk AND subject_kind = :kind AND subject_id = :subject
                            )
                            """.replace("random_uuid()", "gen_random_uuid()"))
                    .param("sv", chunk.sourceVersionId()).param("ws", chunk.workspaceId())
                    .param("model", model).param("prompt", promptVersion).param("confidence", node.confidence())
                    .param("chunk", chunk.id()).param("kind", node.kind()).param("subject", id)
                    .param("quote", node.evidenceQuote()).update();
        }

        for (var claim : knowledge.claims()) {
            jdbc.sql("""
                            INSERT INTO knowledge_claims(id, source_version_id, workspace_id, model, prompt_version,
                                confidence, chunk_id, text, evidence_quote)
                            SELECT gen_random_uuid(), :sv, :ws, :model, :prompt, :confidence, :chunk, :text, :quote
                            WHERE NOT EXISTS (
                                SELECT 1 FROM knowledge_claims WHERE chunk_id = :chunk AND text = :text
                            )
                            """)
                    .param("sv", chunk.sourceVersionId()).param("ws", chunk.workspaceId())
                    .param("model", model).param("prompt", promptVersion).param("confidence", claim.confidence())
                    .param("chunk", chunk.id()).param("text", claim.text()).param("quote", claim.evidenceQuote()).update();
        }

        for (var relationship : knowledge.relationships()) {
            UUID subject = nodeId(chunk.sourceVersionId(), relationship.subject().kind(),
                    relationship.subject().type(), relationship.subject().normalizedName());
            UUID object = nodeId(chunk.sourceVersionId(), relationship.object().kind(),
                    relationship.object().type(), relationship.object().normalizedName());
            jdbc.sql("""
                            INSERT INTO knowledge_relationships(id, source_version_id, workspace_id, model, prompt_version,
                                confidence, subject_kind, subject_id, predicate, raw_predicate, object_kind, object_id,
                                evidence_chunk_id, evidence_quote)
                            SELECT gen_random_uuid(), :sv, :ws, :model, :prompt, :confidence, :skind, :subject,
                                   :predicate, :raw, :okind, :object, :chunk, :quote
                            WHERE NOT EXISTS (
                                SELECT 1 FROM knowledge_relationships
                                WHERE evidence_chunk_id = :chunk AND subject_id = :subject
                                  AND object_id = :object AND predicate = :predicate
                            )
                            """)
                    .param("sv", chunk.sourceVersionId()).param("ws", chunk.workspaceId())
                    .param("model", model).param("prompt", promptVersion)
                    .param("confidence", relationship.relationship().confidence())
                    .param("skind", relationship.subject().kind()).param("subject", subject)
                    .param("predicate", relationship.predicate()).param("raw", relationship.rawPredicate())
                    .param("okind", relationship.object().kind()).param("object", object)
                    .param("chunk", chunk.id()).param("quote", relationship.relationship().evidenceQuote()).update();
        }

        jdbc.sql("UPDATE document_chunks SET knowledge_extracted_at = now() WHERE id = :id")
                .param("id", chunk.id()).update();
    }

    private static UUID nodeId(UUID sourceVersionId, String kind, String type, String normalizedName) {
        return UUID.nameUUIDFromBytes((sourceVersionId + "|" + kind + "|" + type + "|" + normalizedName)
                .getBytes(StandardCharsets.UTF_8));
    }

    public record KnowledgeChunk(UUID id, UUID sourceVersionId, UUID workspaceId, String contentHash, String content) {
    }
}
