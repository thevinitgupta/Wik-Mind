package com.wikmind.service.ingestion.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class IngestionResponses {
    private IngestionResponses() {}
    public record Version(UUID id, int number, String status) {}
    public record Counts(long chunks, long enrichedChunks, long embeddedChunks, long entities, long concepts, long claims, long relationships) {
        public Counts plus(Counts other) {
            return new Counts(chunks + other.chunks, enrichedChunks + other.enrichedChunks, embeddedChunks + other.embeddedChunks,
                    entities + other.entities, concepts + other.concepts, claims + other.claims, relationships + other.relationships);
        }
    }
    public record Job(String status, String stage, int attempt, int maxAttempts, Instant startedAt, Instant completedAt,
                      Instant failedAt, Instant nextAttemptAt, String errorCode, String errorMessage) {}
    public record Stage(String stage, String state) {}
    public record Document(String title, Integer pageCount, int charCount, String parser) {}
    public record Processing(Version version, Job job, List<Stage> stages, Counts counts, Document document) {}
    public record Chunk(UUID id, int index, String type, List<String> sectionPath, Integer pageStart, Integer pageEnd,
                        int tokenCount, String text, String summary, List<String> keywords, Object questions, String enrichmentStatus) {}
    public record ChunkPage(List<Chunk> content, int page, int size, long totalElements, int totalPages) {}
    public record Entity(UUID id, String name, String type, String description, double confidence) {}
    public record Concept(UUID id, String name, String description, double confidence) {}
    public record Claim(String text, String evidenceQuote, int chunkIndex, Integer page, double confidence) {}
    public record Relationship(String subject, String predicate, String object, String evidenceQuote,
                               int chunkIndex, double confidence) {}
    public record Knowledge(List<Entity> entities, List<Concept> concepts, List<Claim> claims,
                            List<Relationship> relationships, boolean truncated) {}
    public record Insights(long sources, long readySources, long concepts, long entities, long claims,
                           long relationships, long chunks) {}
}
