package com.wikmind.worker.normalization;

import com.wikmind.worker.extraction.ExtractedDocument;
import com.wikmind.worker.extraction.ExtractedPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentNormalizerTest {

    private final DocumentNormalizer normalizer = new DocumentNormalizer();

    @ParameterizedTest
    @CsvSource({
            "'Café','Café'",
            "'A\r\nB','A\nB'",
            "'a\u00ADb','ab'",
            "'\uFB01le','file'",
            "'word-\nwrap','wordwrap'",
            "'a   b','a b'",
            "'a\n\n\nb','a\n\nb'"
    })
    void normalizesProse(String input, String expected) {
        assertThat(TextNormalizer.prose(input, true)).isEqualTo(expected);
    }

    @Test
    void codePreservesInternalWhitespace() {
        assertThat(TextNormalizer.code("  a   b\r\n\tc  "))
                .isEqualTo("  a   b\n\tc");
    }

    @Test
    void removesPdfHeadersAndFootersFromMoreThanHalfOfPages() {
        ExtractedDocument source = new ExtractedDocument("guide.pdf", "application/pdf", List.of(
                new ExtractedPage(1, "Report\nHeader\nFirst page body.\nPage 1"),
                new ExtractedPage(2, "Report\nHeader\nSecond page body.\nPage 2"),
                new ExtractedPage(3, "Report\nHeader\nThird page body.\nPage 3")), "unused", 3,
                List.of(), Map.of(), List.of());

        var result = normalizer.normalize(source);

        assertThat(result.pages()).allSatisfy(page -> assertThat(page.text())
                .doesNotContain("Report").doesNotContain("Header"));
        assertThat(result.text()).contains("First page body.", "Second page body.", "Third page body.");
    }
}
