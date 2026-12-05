package com.wikmind.worker.knowledge;

import java.util.List;

public final class KnowledgeModels {
    private KnowledgeModels() {
    }

    public record RawExtraction(List<Claim> claims, List<Concept> concepts, List<Entity> entities) {
        public RawExtraction {
            claims = claims == null ? List.of() : List.copyOf(claims);
            concepts = concepts == null ? List.of() : List.copyOf(concepts);
            entities = entities == null ? List.of() : List.copyOf(entities);
        }
    }

    public record ClaimsResponse(List<Claim> claims) {
    }

    public record RelationshipResponse(List<Relationship> relationships) {
    }

    public record Claim(String text, String evidenceQuote, double confidence) {
    }

    public record Concept(String name, String description, String evidenceQuote, double confidence) {
    }

    public record Entity(String name, String entityType, String description, String evidenceQuote, double confidence) {
    }

    public record Relationship(String subject, String predicate, String object, String evidenceQuote, double confidence) {
    }

    public record ValidRelationship(Relationship relationship, Node subject, Node object, String predicate,
                                    String rawPredicate) {
    }

    public record Node(String kind, String name, String normalizedName, String type, String description,
                       double confidence, String evidenceQuote) {
    }

    public record ValidKnowledge(List<Claim> claims, List<Node> nodes, List<ValidRelationship> relationships) {
    }
}
