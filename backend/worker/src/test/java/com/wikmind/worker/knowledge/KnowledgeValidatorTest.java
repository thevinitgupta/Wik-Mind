package com.wikmind.worker.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.wikmind.worker.knowledge.KnowledgeModels.*;
import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeValidatorTest {
    private final KnowledgeValidator validator = new KnowledgeValidator();

    @Test
    void rejectsUnsupportedEvidenceAndDanglingRelationships() {
        var extracted = new RawExtraction(
                List.of(new Claim("Invented", "not in source", .8)),
                List.of(new Concept("Search", "method", "Search", .7)),
                List.of(new Entity("WikMind", "technology", "app", "WikMind", .9)));
        var relationships = new RelationshipResponse(List.of(
                new Relationship("WikMind", "USES", "Search", "WikMind uses Search", .8),
                new Relationship("Ghost", "USES", "Search", "WikMind uses Search", .8)));

        var result = validator.validate("  WikMind uses Search for recall. ", extracted, relationships);
        assertThat(result.claims()).isEmpty();
        assertThat(result.nodes()).hasSize(2);
        assertThat(result.relationships()).hasSize(1);
    }

    @Test
    void normalizesUnknownPredicatesAndDeduplicatesNodes() {
        var extracted = new RawExtraction(List.of(),
                List.of(new Concept("  Java  ", null, "Java", .3),
                        new Concept("java", null, "JAVA is used", .4)),
                List.of());
        var relationships = new RelationshipResponse(List.of(
                new Relationship("Java", "powered by", "java", "Java is used", 2)));

        var result = validator.validate("Java is used", extracted, relationships);
        assertThat(result.nodes()).hasSize(1);
        assertThat(result.relationships().getFirst().predicate()).isEqualTo("RELATED_TO");
        assertThat(result.relationships().getFirst().rawPredicate()).isEqualTo("powered by");
        assertThat(result.relationships().getFirst().relationship().confidence()).isEqualTo(1);
    }
}
