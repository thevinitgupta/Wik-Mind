package com.wikmind.worker.chunking;

import com.wikmind.worker.normalization.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SemanticChunkerTest {

    private static final UUID SOURCE_VERSION = UUID.fromString("19c7e1d2-b4f5-4b20-91b7-a516dc248d31");

    private final TokenCounter tokenCounter = new TokenCounter();

    @Test
    void preservesOrderAndDoesNotPackAcrossSections() {
        SemanticChunker chunker = chunker(100, 0, 8);
        StructuredDocument document = document(
                section(List.of("One"), paragraph("Alpha.", 0), paragraph("Beta.", 1)),
                section(List.of("Two"), paragraph("Gamma.", 2)));

        List<DocumentChunk> chunks = chunker.chunk(SOURCE_VERSION, document);

        assertThat(chunks).extracting(DocumentChunk::content)
                .containsExactly("Alpha.\n\nBeta.", "Gamma.");
        assertThat(chunks).extracting(DocumentChunk::sectionPath)
                .containsExactly(List.of("One"), List.of("Two"));
        assertThat(chunks).extracting(DocumentChunk::chunkIndex).containsExactly(0, 1);
    }

    @Test
    void keepsTablesAndCodeSeparateAndSplitsOversizedAtomicBlocks() {
        SemanticChunker chunker = chunker(12, 0, 2);
        String table = "Name\tValue\nA\talpha\nB\tbeta\nC\tgamma\nD\tdelta";
        String code = "line1();\nline2();\nline3();\nline4();\nline5();\nline6();";
        StructuredDocument input = document(section(List.of("Data"),
                new TableBlock(table, 1, 1, 0, table.length()),
                new CodeBlock(code, "java", 1, 1, table.length(), table.length() + code.length())));

        List<DocumentChunk> chunks = chunker.chunk(SOURCE_VERSION, input);

        assertThat(chunks).anySatisfy(chunk -> {
            assertThat(chunk.chunkType()).isEqualTo(ChunkType.TABLE);
            assertThat(chunk.content()).startsWith("Name\tValue");
        });
        assertThat(chunks).filteredOn(chunk -> chunk.chunkType() == ChunkType.TABLE).hasSizeGreaterThan(1);
        assertThat(chunks).filteredOn(chunk -> chunk.chunkType() == ChunkType.CODE).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.tokenCount()).isLessThanOrEqualTo(12));
    }

    @Test
    void splitsOversizedParagraphBySentencesWithOverlap() {
        SemanticChunker chunker = chunker(14, 0, 3);
        String text = "Alpha has several useful words for overlap. Beta has several useful words for continuity. "
                + "Gamma has several useful words for completion. Delta closes the paragraph.";
        StructuredDocument input = document(section(List.of(), paragraph(text, 0)));

        List<DocumentChunk> chunks = chunker.chunk(SOURCE_VERSION, input);

        assertThat(chunks).hasSizeGreaterThan(2);
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.chunkType()).isEqualTo(ChunkType.PARAGRAPH);
            assertThat(chunk.tokenCount()).isLessThanOrEqualTo(14);
        });
        assertThat(chunks.get(1).content()).contains("Beta");
        assertThat(lastWords(chunks.get(0).content(), 3))
                .anyMatch(word -> firstWords(chunks.get(1).content(), 3).contains(word));
    }

    @Test
    void ordinaryBlockSplitsDoNotOverlap() {
        SemanticChunker chunker = chunker(6, 0, 3);
        StructuredDocument input = document(section(List.of(),
                paragraph("one unique marker", 0), paragraph("two different marker", 1),
                paragraph("three final marker", 2)));

        List<DocumentChunk> chunks = chunker.chunk(SOURCE_VERSION, input);

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks.get(0).content()).doesNotContain("two different");
        assertThat(chunks.get(1).content()).doesNotContain("one unique");
    }

    @Test
    void idsAndHashesAreDeterministicButConfigAffectsContentAndIdNamespace() {
        StructuredDocument input = document(section(List.of("Stable"),
                paragraph("Alpha beta gamma delta epsilon zeta. More words continue this document.", 0)));
        SemanticChunker first = chunker(8, 0, 2);
        SemanticChunker equivalent = chunker(8, 0, 2);
        List<DocumentChunk> chunks1 = first.chunk(SOURCE_VERSION, input);
        List<DocumentChunk> chunks2 = equivalent.chunk(SOURCE_VERSION, input);

        assertThat(chunks2).isEqualTo(chunks1);
        ChunkingProperties changedProperties = properties(9, 0, 2);
        changedProperties.setStrategy("semantic-v2");
        List<DocumentChunk> changed = new SemanticChunker(tokenCounter, changedProperties)
                .chunk(SOURCE_VERSION, input);

        assertThat(changed).extracting(DocumentChunk::strategy).containsOnly("semantic-v2");
        assertThat(changed.getFirst().id()).isNotEqualTo(chunks1.getFirst().id());
        List<DocumentChunk> smallerLimit = chunker(5, 0, 1).chunk(SOURCE_VERSION, input);
        assertThat(smallerLimit).hasSizeGreaterThan(changed.size());
        assertThat(chunks1).allSatisfy(chunk -> assertThat(chunk.contentHash())
                .matches("[0-9a-f]{64}"));
    }

    @Test
    void rejectsInvalidConfiguration() {
        ChunkingProperties properties = properties(8, 9, 1);

        assertThatThrownBy(() -> new SemanticChunker(tokenCounter, properties)
                .chunk(SOURCE_VERSION, document(section(List.of(), paragraph("text", 0)))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private SemanticChunker chunker(int max, int min, int overlap) {
        return new SemanticChunker(tokenCounter, properties(max, min, overlap));
    }

    private static ChunkingProperties properties(int max, int min, int overlap) {
        ChunkingProperties properties = new ChunkingProperties();
        properties.setMaxTokens(max);
        properties.setMinTokens(min);
        properties.setOverlapTokens(overlap);
        return properties;
    }

    private static StructuredDocument document(Section... sections) {
        return new StructuredDocument("Test", List.of(sections), Map.of());
    }

    private static Section section(List<String> path, Block... blocks) {
        return new Section(path, 1, List.of(blocks));
    }

    private static ParagraphBlock paragraph(String text, int index) {
        return new ParagraphBlock(text, 1, 1, index * 100, index * 100 + text.length());
    }

    private static List<String> firstWords(String content, int count) {
        String[] split = content.strip().split("\\s+");
        return List.of(split).subList(0, Math.min(count, split.length));
    }

    private static List<String> lastWords(String content, int count) {
        List<String> words = List.of(content.strip().split("\\s+"));
        return words.subList(Math.max(0, words.size() - count), words.size());
    }
}
