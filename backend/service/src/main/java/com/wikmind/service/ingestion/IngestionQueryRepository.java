package com.wikmind.service.ingestion;

import com.wikmind.service.ingestion.dto.IngestionResponses.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class IngestionQueryRepository {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public IngestionQueryRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public Version resolveVersion(UUID workspaceId, UUID sourceId, UUID versionId) {
        String sql = """
                SELECT sv.id, sv.version_number, sv.status
                FROM source_versions sv JOIN sources s ON s.id=sv.source_id
                WHERE s.workspace_id=:ws AND s.id=:source AND (:version IS NULL OR sv.id=:version)
                ORDER BY CASE WHEN :version IS NULL THEN (s.latest_version_id=sv.id)::int ELSE 1 END DESC,
                         sv.version_number DESC LIMIT 1
                """;
        return jdbc.sql(sql).param("ws", workspaceId).param("source", sourceId).param("version", versionId)
                .query((rs, n) -> new Version(rs.getObject("id", UUID.class), rs.getInt("version_number"), rs.getString("status")))
                .optional().orElseThrow(() -> new com.wikmind.service.common.exceptions.workspace.ResourceNotFoundException("Source version not found"));
    }

    public Job job(UUID versionId) {
        return jdbc.sql("""
                SELECT processing_status, processing_stage, attempt_count, started_at, completed_at, failed_at,
                       next_attempt_at, last_error_code, error_message FROM processing_jobs WHERE source_version_id=:id
                """).param("id", versionId).query((rs, n) -> new Job(rs.getString(1), rs.getString(2), rs.getInt(3),
                0, instant(rs, 4), instant(rs, 5), instant(rs, 6), instant(rs, 7), rs.getString(8), rs.getString(9)))
                .optional().orElse(null);
    }

    public Document document(UUID workspaceId, UUID versionId) {
        return jdbc.sql("SELECT title,page_count,char_count,parser FROM documents WHERE workspace_id=:ws AND source_version_id=:version")
                .param("ws", workspaceId).param("version", versionId)
                .query((rs,n) -> new Document(rs.getString(1), (Integer)rs.getObject(2), rs.getInt(3), rs.getString(4)))
                .optional().orElse(null);
    }

    public Counts counts(UUID workspaceId, UUID versionId) {
        return jdbc.sql("""
                SELECT
                  (SELECT count(*) FROM document_chunks c WHERE c.workspace_id=:ws AND c.source_version_id=:version),
                  (SELECT count(*) FROM document_chunks c WHERE c.workspace_id=:ws AND c.source_version_id=:version AND c.enrichment_status='COMPLETED'),
                  (SELECT count(*) FROM chunk_embeddings e WHERE e.workspace_id=:ws AND e.source_version_id=:version),
                  (SELECT count(*) FROM knowledge_entities e WHERE e.workspace_id=:ws AND e.source_version_id=:version),
                  (SELECT count(*) FROM knowledge_concepts e WHERE e.workspace_id=:ws AND e.source_version_id=:version),
                  (SELECT count(*) FROM knowledge_claims e WHERE e.workspace_id=:ws AND e.source_version_id=:version),
                  (SELECT count(*) FROM knowledge_relationships e WHERE e.workspace_id=:ws AND e.source_version_id=:version)
                """).param("ws", workspaceId).param("version", versionId)
                .query((rs,n) -> new Counts(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),rs.getLong(5),rs.getLong(6),rs.getLong(7)))
                .single();
    }

    public List<UUID> latestReadyVersions(UUID workspaceId) {
        return jdbc.sql("""
                SELECT sv.id FROM sources s JOIN source_versions sv ON sv.id=s.latest_version_id
                WHERE s.workspace_id=:ws AND sv.status='READY'
                """).param("ws", workspaceId).query(UUID.class).list();
    }

    public ChunkPage chunks(UUID workspaceId, UUID versionId, int page, int size) {
        long total = jdbc.sql("SELECT count(*) FROM document_chunks WHERE workspace_id=:ws AND source_version_id=:version")
                .param("ws", workspaceId).param("version", versionId).query(Long.class).single();
        List<Chunk> rows = jdbc.sql("""
                SELECT id,chunk_index,chunk_type,section_path,page_start,page_end,token_count,content,summary,
                       keywords,hypothetical_questions,enrichment_status FROM document_chunks
                WHERE workspace_id=:ws AND source_version_id=:version
                ORDER BY chunk_index LIMIT :limit OFFSET :offset
                """).param("ws",workspaceId).param("version",versionId).param("limit",size).param("offset",page*size)
                .query((rs,n) -> new Chunk(rs.getObject(1,UUID.class),rs.getInt(2),rs.getString(3), list(rs.getArray(4)),
                        (Integer)rs.getObject(5),(Integer)rs.getObject(6),rs.getInt(7),rs.getString(8),rs.getString(9),
                        list(rs.getArray(10)), json(rs.getString(11)),rs.getString(12))).list();
        return new ChunkPage(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public Knowledge knowledge(UUID workspaceId, UUID versionId) {
        List<Entity> entities = jdbc.sql("SELECT id,name,entity_type,description,confidence FROM knowledge_entities WHERE workspace_id=:ws AND source_version_id=:v ORDER BY name LIMIT 501")
                .param("ws",workspaceId).param("v",versionId).query((rs,n)->new Entity(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getDouble(5))).list();
        List<Concept> concepts = jdbc.sql("SELECT id,name,description,confidence FROM knowledge_concepts WHERE workspace_id=:ws AND source_version_id=:v ORDER BY name LIMIT 501")
                .param("ws",workspaceId).param("v",versionId).query((rs,n)->new Concept(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getDouble(4))).list();
        List<Claim> claims = jdbc.sql("SELECT c.text,c.evidence_quote,d.chunk_index,d.page_start,c.confidence FROM knowledge_claims c JOIN document_chunks d ON d.id=c.chunk_id WHERE c.workspace_id=:ws AND c.source_version_id=:v ORDER BY c.created_at LIMIT 501")
                .param("ws",workspaceId).param("v",versionId).query((rs,n)->new Claim(rs.getString(1),rs.getString(2),rs.getInt(3),(Integer)rs.getObject(4),rs.getDouble(5))).list();
        List<Relationship> relationships = jdbc.sql("""
                SELECT CASE WHEN r.subject_kind='ENTITY' THEN se.name ELSE sc.name END,
                       r.predicate, CASE WHEN r.object_kind='ENTITY' THEN oe.name ELSE oc.name END,
                       r.evidence_quote,d.chunk_index,r.confidence
                FROM knowledge_relationships r JOIN document_chunks d ON d.id=r.evidence_chunk_id
                LEFT JOIN knowledge_entities se ON r.subject_kind='ENTITY' AND se.id=r.subject_id
                LEFT JOIN knowledge_concepts sc ON r.subject_kind='CONCEPT' AND sc.id=r.subject_id
                LEFT JOIN knowledge_entities oe ON r.object_kind='ENTITY' AND oe.id=r.object_id
                LEFT JOIN knowledge_concepts oc ON r.object_kind='CONCEPT' AND oc.id=r.object_id
                WHERE r.workspace_id=:ws AND r.source_version_id=:v ORDER BY r.created_at LIMIT 501
                """).param("ws",workspaceId).param("v",versionId).query((rs,n)->new Relationship(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5),rs.getDouble(6))).list();
        boolean truncated = entities.size()>500 || concepts.size()>500 || claims.size()>500 || relationships.size()>500;
        return new Knowledge(cap(entities),cap(concepts),cap(claims),cap(relationships),truncated);
    }

    public long sourceCount(UUID workspaceId) {
        return jdbc.sql("SELECT count(*) FROM sources WHERE workspace_id=:ws").param("ws",workspaceId).query(Long.class).single();
    }
    private static Instant instant(java.sql.ResultSet rs,int i) throws java.sql.SQLException {
        var t=rs.getTimestamp(i); return t==null?null:t.toInstant();
    }
    private static List<String> list(java.sql.Array array) throws java.sql.SQLException {
        if (array==null) return List.of(); return List.of((String[])array.getArray());
    }
    private Object json(String value) { if(value==null)return null; return mapper.readValue(value,new TypeReference<>(){}); }
    private static <T> List<T> cap(List<T> values) { return values.size()>500?values.subList(0,500):values; }
}
