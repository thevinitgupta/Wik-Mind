package com.wikmind.worker.extraction;

import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import com.wikmind.worker.storage.SourceDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentExtractorRegistryTest {

    private final DocumentExtractorRegistry registry = new DocumentExtractorRegistry(List.of(
            new PdfDocumentExtractor(), new TextDocumentExtractor(), new MarkdownDocumentExtractor()));

    @TempDir
    Path dir;

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "application/pdf|PdfDocumentExtractor",
            "Application/PDF|PdfDocumentExtractor",
            "text/plain; charset=UTF-8|TextDocumentExtractor",
            "text/markdown|MarkdownDocumentExtractor",
            "text/x-markdown|MarkdownDocumentExtractor"
    })
    void routesByNormalizedContentType(String contentType, String expected) {
        assertThat(registry.extractorFor(contentType).getClass().getSimpleName()).isEqualTo(expected);
    }

    @Test
    void rejectsUnsupportedContentType() {
        assertThatThrownBy(() -> registry.extractorFor("application/msword"))
                .isInstanceOfSatisfying(NonRetryableProcessingException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ProcessingErrorCode.UNSUPPORTED_CONTENT_TYPE));
    }

    @Test
    void rejectsWhitespaceOnlyText() throws Exception {
        Path file = Files.writeString(dir.resolve("empty.txt"), " \n\t\n");

        assertThatThrownBy(() -> registry.extract(new SourceDocument(file, 4, "text/plain", "empty.txt")))
                .isInstanceOfSatisfying(NonRetryableProcessingException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ProcessingErrorCode.NO_EXTRACTABLE_TEXT));
    }

    @Test
    void rejectsPdfWithoutTextLayer() {
        Path file = TestPdfs.write(dir.resolve("scan.pdf"), List.of(List.of(), List.of()));

        assertThatThrownBy(() -> registry.extract(new SourceDocument(file, 0, "application/pdf", "scan.pdf")))
                .isInstanceOfSatisfying(NonRetryableProcessingException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ProcessingErrorCode.NO_EXTRACTABLE_TEXT));
    }
}
