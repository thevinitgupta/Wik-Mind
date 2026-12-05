package com.wikmind.worker.ai;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import com.wikmind.worker.observability.PipelineMetrics;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

@Repository
public class AiResultCache {
    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final PipelineMetrics metrics;

    public AiResultCache(JdbcClient jdbc, ObjectMapper objectMapper, PipelineMetrics metrics) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    public <T> Optional<T> get(String key, Class<T> type) {
        Optional<T> result = jdbc.sql("SELECT result FROM ai_result_cache WHERE cache_key = :key")
                .param("key", key)
                .query(String.class)
                .optional()
                .map(value -> objectMapper.readValue(value, type));
        if (result.isPresent()) metrics.aiCacheHit();
        return result;
    }

    public void put(String key, String task, String model, String promptVersion, Object result) {
        String json = objectMapper.writeValueAsString(result);
        jdbc.sql("""
                        INSERT INTO ai_result_cache(cache_key, task, model, prompt_version, result)
                        VALUES (:key, :task, :model, :promptVersion, CAST(:result AS jsonb))
                        ON CONFLICT (cache_key) DO NOTHING
                        """)
                .param("key", key)
                .param("task", task)
                .param("model", model)
                .param("promptVersion", promptVersion)
                .param("result", json)
                .update();
    }
}
