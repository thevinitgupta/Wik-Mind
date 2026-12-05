package com.wikmind.worker.extraction;

import com.wikmind.worker.storage.SourceDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TextDocumentExtractorTest {

    private final TextDocumentExtractor extractor = new TextDocumentExtractor();

    @TempDir
    Path dir;

    @Test
    void stripsUtf8Bom() throws Exception {
        ExtractedDocument result = extract(concat(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                "Café – naïve".getBytes(StandardCharsets.UTF_8)));

        assertThat(result.text()).isEqualTo("Café – naïve");
        assertThat(result.metadata()).containsEntry("charset", "UTF-8");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void decodesUtf16WithBom() throws Exception {
        ExtractedDocument result = extract(concat(new byte[]{(byte) 0xFF, (byte) 0xFE},
                "Grüße".getBytes(StandardCharsets.UTF_16LE)));

        assertThat(result.text()).isEqualTo("Grüße");
        assertThat(result.metadata()).containsEntry("charset", "UTF-16LE");
    }

    @Test
    void fallsBackToWindows1252WithWarning() throws Exception {
        ExtractedDocument result = extract("Price: 5€ – café".getBytes(TextDecoder.WINDOWS_1252));

        assertThat(result.text()).isEqualTo("Price: 5€ – café");
        assertThat(result.metadata()).containsEntry("charset", "windows-1252");
        assertThat(result.warnings()).singleElement().asString().contains("windows-1252");
    }

    @Test
    void producesSingleLogicalPage() throws Exception {
        ExtractedDocument result = extract("one\n\ntwo".getBytes(StandardCharsets.UTF_8));

        assertThat(result.pageCount()).isNull();
        assertThat(result.pages()).singleElement().satisfies(page -> {
            assertThat(page.pageNumber()).isEqualTo(1);
            assertThat(page.text()).isEqualTo("one\n\ntwo");
        });
    }

    private ExtractedDocument extract(byte[] bytes) throws Exception {
        Path file = Files.write(dir.resolve("doc.txt"), bytes);
        return extractor.extract(new SourceDocument(file, bytes.length, "text/plain", "doc.txt"));
    }

    private static byte[] concat(byte[] a, byte[] b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(a);
        out.writeBytes(b);
        return out.toByteArray();
    }
}
