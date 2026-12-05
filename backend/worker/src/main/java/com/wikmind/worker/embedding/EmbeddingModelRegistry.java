package com.wikmind.worker.embedding;

import com.wikmind.worker.config.AiProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class EmbeddingModelRegistry {
    public static final UUID DEFAULT_MODEL_ID = UUID.fromString("6f0ecf77-25f1-4a6b-90ae-f6f2dbeedb50");

    private final JdbcClient jdbc;
    private final SpringAiEmbeddingService embeddingService;
    private final AiProperties aiProperties;

    public EmbeddingModelRegistry(JdbcClient jdbc, SpringAiEmbeddingService embeddingService,
                                  AiProperties aiProperties) {
        this.jdbc = jdbc;
        this.embeddingService = embeddingService;
        this.aiProperties = aiProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        resolve();
    }

    public RegisteredModel resolve() {
        EmbeddingResult probe = embeddingService.probe();
        String provider = aiProperties.tasks().get("embedding").provider();
        UUID id = jdbc.sql("""
                        WITH upserted AS (
                            INSERT INTO embedding_models(id, provider, model, dimensions)
                            VALUES (:id, :provider, :model, :dimensions)
                            ON CONFLICT (provider, model, dimensions) DO UPDATE SET provider = EXCLUDED.provider
                            RETURNING id
                        )
                        SELECT id FROM upserted
                        """)
                .param("id", isDefault(provider, probe) ? DEFAULT_MODEL_ID : UUID.randomUUID())
                .param("provider", provider)
                .param("model", probe.model())
                .param("dimensions", probe.dimensions())
                .query(UUID.class)
                .single();
        return new RegisteredModel(id, provider, probe.model(), probe.dimensions());
    }

    private static boolean isDefault(String provider, EmbeddingResult probe) {
        return "ollama".equals(provider) && "nomic-embed-text".equals(probe.model()) && probe.dimensions() == 768;
    }

    public record RegisteredModel(UUID id, String provider, String model, int dimensions) {
    }
}
