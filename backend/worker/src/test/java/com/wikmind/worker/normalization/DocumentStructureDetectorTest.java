package com.wikmind.worker.normalization;

import com.wikmind.worker.extraction.ExtractedDocument;
import com.wikmind.worker.extraction.ExtractedPage;
import com.wikmind.worker.extraction.MarkdownDocumentExtractor;
import com.wikmind.worker.extraction.PdfOutlineEntry;
import com.wikmind.worker.normalization.model.*;
import com.wikmind.worker.storage.SourceDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentStructureDetectorTest {

    private final DocumentNormalizer normalizer = new DocumentNormalizer();
    private final DocumentStructureDetector detector = new DocumentStructureDetector();

    @TempDir
    Path dir;

    @Test
    void detectsMarkdownAstSectionsAndAtomicBlockTypes() throws Exception {
        String markdown = """
                ---
                title: Manual
                ---
                # Start
                Introduction.

                ## Details
                - one
                - two

                | A | B |
                |---|---|
                | 1 | 2 |

                ```java
                int  x = 1;
                ```
                """;
        Path file = Files.writeString(dir.resolve("manual.md"), markdown);
        ExtractedDocument extracted = new MarkdownDocumentExtractor().extract(
                new SourceDocument(file, markdown.length(), "text/markdown", "manual.md"));

        StructuredDocument result = detector.detect(normalizer.normalize(extracted));

        assertThat(result.title()).isEqualTo("Manual");
        assertThat(result.metadata()).containsEntry("structure_source", "ast");
        assertThat(result.sections()).extracting(Section::headingPath)
                .containsExactly(List.of("Start"), List.of("Start", "Details"));
        assertThat(result.sections().get(1).blocks().stream().anyMatch(ListBlock.class::isInstance)).isTrue();
        assertThat(result.sections().get(1).blocks().stream().anyMatch(TableBlock.class::isInstance)).isTrue();
        assertThat(result.sections().get(1).blocks()).filteredOn(CodeBlock.class::isInstance)
                .singleElement().satisfies(block -> assertThat(block.text()).contains("int  x = 1;"));
    }

    @Test
    void mapsPdfOutlineEntriesToPageRanges() {
        ExtractedDocument extracted = pdf(List.of(
                new PdfOutlineEntry("One", 1, 1),
                new PdfOutlineEntry("Child", 2, 2),
                new PdfOutlineEntry("Two", 1, 4)));
        StructuredDocument result = detector.detect(normalizer.normalize(extracted));

        assertThat(result.metadata()).containsEntry("structure_source", "outline");
        assertThat(result.sections()).extracting(Section::headingPath)
                .containsExactly(List.of("One"), List.of("One", "Child"), List.of("Two"));
        assertThat(result.sections().get(0).blocks()).allSatisfy(block ->
                assertThat(block.pageEnd()).isEqualTo(1));
        assertThat(result.sections().get(1).blocks()).allSatisfy(block ->
                assertThat(block.pageStart()).isGreaterThanOrEqualTo(2));
        assertThat(result.sections().get(2).blocks()).extracting(Block::pageStart).contains(4, 5);
    }

    @Test
    void pdfWithoutOutlineUsesASectionAndKeepsPageSpans() {
        StructuredDocument result = detector.detect(normalizer.normalize(pdf(List.of())));

        assertThat(result.metadata()).containsEntry("structure_source", "none");
        assertThat(result.sections()).singleElement();
        assertThat(result.sections().getFirst().blocks())
                .extracting(Block::pageStart).containsExactlyInAnyOrder(1, 2, 3, 4, 5);
    }

    @Test
    void detectsTxtParagraphsAndHeuristicHeadings() {
        ExtractedDocument extracted = extracted("plain.txt", "text/plain",
                "INTRODUCTION\n============\n\nFirst paragraph.\n\nSECOND HEADING\n\nSecond paragraph.");

        StructuredDocument result = detector.detect(normalizer.normalize(extracted));

        assertThat(result.metadata()).containsEntry("structure_source", "heuristic");
        assertThat(result.sections()).extracting(Section::headingPath)
                .containsExactly(List.of("INTRODUCTION"), List.of("SECOND HEADING"));
        assertThat(result.sections()).flatExtracting(Section::blocks)
                .filteredOn(ParagraphBlock.class::isInstance).hasSize(2);
    }

    private static ExtractedDocument pdf(List<PdfOutlineEntry> outline) {
        List<ExtractedPage> pages = List.of(
                new ExtractedPage(1, "Page one."),
                new ExtractedPage(2, "Page two."),
                new ExtractedPage(3, "Page three."),
                new ExtractedPage(4, "Page four."),
                new ExtractedPage(5, "Page five."));
        return new ExtractedDocument("book.pdf", "application/pdf", pages, "unused", 5,
                outline, Map.of("title", "Book"), List.of());
    }

    private static ExtractedDocument extracted(String filename, String type, String text) {
        return new ExtractedDocument(filename, type, List.of(new ExtractedPage(1, text)), text,
                null, null, Map.of(), List.of());
    }
}
