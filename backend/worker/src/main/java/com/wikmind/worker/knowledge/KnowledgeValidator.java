package com.wikmind.worker.knowledge;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

import static com.wikmind.worker.knowledge.KnowledgeModels.*;

@Component
public class KnowledgeValidator {
    private static final Pattern CONTROLLED_PREDICATE = Pattern.compile("[A-Z][A-Z0-9_]*");
    private static final Set<String> PREDICATES = Set.of(
            "USES", "PART_OF", "DEPENDS_ON", "IS_A", "CREATED_BY", "LOCATED_IN", "RELATED_TO");
    private static final Set<String> ENTITY_TYPES = Set.of(
            "PERSON", "ORGANIZATION", "PRODUCT", "TECHNOLOGY", "LOCATION", "OTHER");

    public ValidKnowledge validate(String content, RawExtraction extraction, RelationshipResponse response) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        for (Entity entity : extraction.entities()) {
            if (supported(content, entity.evidenceQuote())) {
                String name = normalized(entity.name());
                String type = ENTITY_TYPES.contains(upper(entity.entityType())) ? upper(entity.entityType()) : "OTHER";
                nodes.putIfAbsent("ENTITY|" + name, new Node("ENTITY", entity.name().trim(), name, type,
                        entity.description(), clamp(entity.confidence()), entity.evidenceQuote()));
            }
        }
        for (Concept concept : extraction.concepts()) {
            if (supported(content, concept.evidenceQuote())) {
                String name = normalized(concept.name());
                nodes.putIfAbsent("CONCEPT|" + name, new Node("CONCEPT", concept.name().trim(), name, "OTHER",
                        concept.description(), clamp(concept.confidence()), concept.evidenceQuote()));
            }
        }

        List<Claim> claims = extraction.claims().stream()
                .filter(claim -> supported(content, claim.evidenceQuote()))
                .filter(claim -> claim.text() != null && !claim.text().isBlank())
                .map(claim -> new Claim(claim.text().trim(), claim.evidenceQuote().trim(),
                        clamp(claim.confidence())))
                .distinct()
                .toList();

        List<ValidRelationship> relationships = new ArrayList<>();
        if (response != null) {
            for (Relationship relationship : response.relationships()) {
                if (!supported(content, relationship.evidenceQuote())) {
                    continue;
                }
                Node subject = findNode(nodes, relationship.subject());
                Node object = findNode(nodes, relationship.object());
                if (subject == null || object == null) {
                    continue;
                }
                String raw = relationship.predicate() == null ? "" : relationship.predicate().trim();
                String candidate = raw.toUpperCase(Locale.ROOT);
                String predicate = CONTROLLED_PREDICATE.matcher(candidate).matches() && PREDICATES.contains(candidate)
                        ? candidate : "RELATED_TO";
                relationships.add(new ValidRelationship(
                        new Relationship(subject.name(), predicate, object.name(),
                                relationship.evidenceQuote().trim(), clamp(relationship.confidence())),
                        subject, object, predicate, predicate.equals(candidate) ? null : raw));
            }
        }
        return new ValidKnowledge(claims, List.copyOf(nodes.values()), List.copyOf(relationships));
    }

    public static boolean supported(String content, String quote) {
        return quote != null && !quote.isBlank()
                && normalizeWhitespace(content).toLowerCase(Locale.ROOT)
                .contains(normalizeWhitespace(quote).toLowerCase(Locale.ROOT));
    }

    static String normalized(String value) {
        return normalizeWhitespace(value).toLowerCase(Locale.ROOT);
    }

    private static String normalizeWhitespace(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFKC)
                .trim().replaceAll("\\s+", " ");
    }

    private static Node findNode(Map<String, Node> nodes, String name) {
        if (name == null) {
            return null;
        }
        String normalized = normalized(name);
        return nodes.values().stream().filter(node -> node.normalizedName().equals(normalized)).findFirst().orElse(null);
    }

    private static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static double clamp(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }
        return Math.max(0, Math.min(1, value));
    }
}
