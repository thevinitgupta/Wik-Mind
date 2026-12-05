package com.wikmind.worker.extraction;

import java.util.List;
import java.util.Map;

/**
 * Raw parser output. Source identifiers live on the {@link com.wikmind.worker.processing.ProcessingContext}.
 *
 * @param pageCount       number of physical pages; {@code null} for non-paginated formats
 * @param nativeStructure parser-specific structure (commonmark {@code Node}, list of {@link PdfOutlineEntry});
 *                        never persisted
 * @param metadata        parser, parserVersion, title, author, limitations
 */
public record ExtractedDocument(
        String filename,
        String contentType,
        List<ExtractedPage> pages,
        String text,
        Integer pageCount,
        Object nativeStructure,
        Map<String, Object> metadata,
        List<String> warnings
) {

    public ExtractedDocument {
        pages = List.copyOf(pages);
        metadata = Map.copyOf(metadata);
        warnings = List.copyOf(warnings);
    }

    public boolean isBlank() {
        return text == null || text.isBlank();
    }
}
