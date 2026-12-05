package com.wikmind.worker.extraction;

import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.processing.failure.ProcessingErrorCode;
import com.wikmind.worker.storage.SourceDocument;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfDocumentExtractorTest {

    private final PdfDocumentExtractor extractor = new PdfDocumentExtractor();

    @TempDir
    Path dir;

    @Test
    void extractsTextPerPageWithOutlineAndInfo() {
        Path file = TestPdfs.write(dir.resolve("guide.pdf"), List.of(
                List.of("Introduction", "", "Alpha paragraph text."),
                List.of("Setup", "", "Beta paragraph text."),
                List.of("Gamma paragraph text.")
        ), document -> {
            document.getDocumentInformation().setTitle("The Guide");
            document.getDocumentInformation().setAuthor("Ada");
            PDDocumentOutline outline = TestPdfs.outline(document);
            PDOutlineItem intro = TestPdfs.bookmark(document, outline, "Introduction", 1);
            TestPdfs.bookmark(document, intro, "Setup", 2);
        });

        ExtractedDocument result = extractor.extract(source(file));

        assertThat(result.pageCount()).isEqualTo(3);
        assertThat(result.pages()).extracting(ExtractedPage::pageNumber).containsExactly(1, 2, 3);
        assertThat(result.pages().get(0).text()).contains("Alpha paragraph text.").doesNotContain("Beta");
        assertThat(result.pages().get(2).text()).contains("Gamma paragraph text.");
        assertThat(result.text()).contains("Alpha", "Beta", "Gamma");
        assertThat(result.nativeStructure()).isEqualTo(List.of(
                new PdfOutlineEntry("Introduction", 1, 1),
                new PdfOutlineEntry("Setup", 2, 2)));
        assertThat(result.metadata())
                .containsEntry("title", "The Guide")
                .containsEntry("author", "Ada")
                .containsEntry("parser", "pdfbox")
                .containsEntry("limitations", PdfDocumentExtractor.LIMITATIONS);
    }

    @Test
    void separatesParagraphsWithBlankLine() {
        Path file = TestPdfs.write(dir.resolve("p.pdf"), List.of(List.of("First line", "", "Second para")));

        String text = extractor.extract(source(file)).pages().get(0).text();

        assertThat(text).containsPattern("First line\\n\\s*\\n\\s*Second para");
    }

    @Test
    void passwordProtectedPdfIsCorrupt() {
        Path file = encrypted("locked.pdf", "user-secret", new AccessPermission());

        assertCorrupt(file);
    }

    @Test
    void encryptedPdfForbiddingExtractionIsCorrupt() {
        AccessPermission permission = new AccessPermission();
        permission.setCanExtractContent(false);
        Path file = encrypted("no-copy.pdf", "", permission);

        assertCorrupt(file);
    }

    @Test
    void garbageBytesAreCorrupt() throws IOException {
        Path file = Files.writeString(dir.resolve("bad.pdf"), "not a pdf at all");

        assertCorrupt(file);
    }

    private Path encrypted(String name, String userPassword, AccessPermission permission) {
        return TestPdfs.write(dir.resolve(name), List.of(List.of("Secret text")), document -> {
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-secret", userPassword, permission);
            policy.setEncryptionKeyLength(128);
            try {
                document.protect(policy);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private void assertCorrupt(Path file) {
        assertThatThrownBy(() -> extractor.extract(source(file)))
                .isInstanceOfSatisfying(NonRetryableProcessingException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ProcessingErrorCode.CORRUPT_DOCUMENT));
    }

    private static SourceDocument source(Path file) {
        return new SourceDocument(file, file.toFile().length(), "application/pdf", file.getFileName().toString());
    }
}
