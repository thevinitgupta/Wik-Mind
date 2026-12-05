package com.wikmind.service.search;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Repository
public class SearchRepository {
    private final JdbcClient jdbc;
    public SearchRepository(JdbcClient jdbc){this.jdbc=jdbc;}

    public List<Hit> fts(UUID workspaceId,UUID sourceId,String query,int top) {
        return jdbc.sql("""
                WITH q AS (SELECT websearch_to_tsquery('english', :q) query)
                SELECT c.id,s.id,s.name,sv.id,sv.version_number,c.chunk_index,c.section_path,c.page_start,c.page_end,c.summary,
                       ts_headline('english',c.content,q.query,'StartSel=«,StopSel=»,MaxFragments=1,MaxWords=40') snippet,
                       ts_rank_cd(c.search_vector,q.query,32) score
                FROM document_chunks c CROSS JOIN q
                JOIN sources s ON s.id=(SELECT source_id FROM source_versions WHERE id=c.source_version_id)
                JOIN source_versions sv ON sv.id=c.source_version_id
                WHERE c.workspace_id=:ws AND s.latest_version_id=sv.id AND sv.status='READY'
                  AND (:source IS NULL OR s.id=:source) AND c.search_vector @@ q.query
                ORDER BY score DESC,c.id LIMIT :limit
                """).param("q",query).param("ws",workspaceId).param("source",sourceId).param("limit",top)
                .query((rs,n)->from(rs, n+1, "FTS", 0)).list();
    }

    public List<Hit> vector(UUID workspaceId,UUID sourceId,float[] query,UUID modelId,int dimensions,int top) {
        String vector=toVector(query);
        try { jdbc.sql("SET LOCAL hnsw.iterative_scan = 'relaxed_order'").update(); } catch(Exception ignored) { top*=10; }
        return jdbc.sql("""
                WITH candidates AS (
                  SELECT chunk_id, embedding::vector(%d) <=> CAST(:query AS vector(%d)) distance
                  FROM chunk_embeddings
                  WHERE embedding_model_id=:model AND workspace_id=:ws
                  ORDER BY embedding::vector(%d) <=> CAST(:query AS vector(%d)) LIMIT 50
                )
                SELECT c.id,s.id,s.name,sv.id,sv.version_number,c.chunk_index,c.section_path,c.page_start,c.page_end,c.summary,
                       left(c.content,300) snippet,ca.distance score
                FROM candidates ca JOIN document_chunks c ON c.id=ca.chunk_id
                JOIN source_versions sv ON sv.id=c.source_version_id JOIN sources s ON s.id=sv.source_id
                WHERE s.workspace_id=:ws AND s.latest_version_id=sv.id AND sv.status='READY'
                  AND (:source IS NULL OR s.id=:source)
                ORDER BY ca.distance,c.id LIMIT :limit
                """.formatted(dimensions,dimensions,dimensions,dimensions))
                .param("query",vector).param("model",modelId).param("ws",workspaceId).param("source",sourceId).param("limit",top)
                .query((rs,n)->from(rs,n+1,"VECTOR",0)).list();
    }

    public int embeddingDimensions(UUID modelId) {
        return jdbc.sql("SELECT dimensions FROM embedding_models WHERE id=:id").param("id",modelId).query(Integer.class)
                .single();
    }

    public boolean sourceExists(UUID workspaceId,UUID sourceId) {
        return jdbc.sql("SELECT EXISTS(SELECT 1 FROM sources WHERE id=:id AND workspace_id=:ws)").param("id",sourceId).param("ws",workspaceId)
                .query(Boolean.class).single();
    }

    static Hit from(java.sql.ResultSet rs,int rank,String origin,double ignored) throws SQLException {
        java.sql.Array array=rs.getArray(7);
        List<String> path=array==null?List.of():List.of((String[])array.getArray());
        return new Hit(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),rs.getObject(4,UUID.class),
                rs.getInt(5),rs.getInt(6),path,(Integer)rs.getObject(8),(Integer)rs.getObject(9),rs.getString(10),
                rs.getString(11),origin.equals("VECTOR")?rs.getDouble(12):rs.getDouble(12),rank,origin);
    }
    public static String toVector(float[] values) {
        StringBuilder b=new StringBuilder("["); for(int i=0;i<values.length;i++){if(i>0)b.append(',');b.append(Float.toString(values[i]));}
        return b.append(']').toString();
    }
    public record Hit(UUID chunkId,UUID sourceId,String sourceName,UUID versionId,int versionNumber,int chunkIndex,
                      List<String> sectionPath,Integer pageStart,Integer pageEnd,String summary,String rawSnippet,
                      double rawScore,int rank,String origin){}
}
