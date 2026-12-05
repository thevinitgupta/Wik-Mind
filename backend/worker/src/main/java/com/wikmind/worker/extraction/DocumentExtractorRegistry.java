package com.wikmind.worker.extraction;

import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.storage.SourceDocument;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.NO_EXTRACTABLE_TEXT;
import static com.wikmind.worker.processing.failure.ProcessingErrorCode.UNSUPPORTED_CONTENT_TYPE;

@Component
public class DocumentExtractorRegistry {

    private final List<DocumentExtractor> extractors;

    public DocumentExtractorRegistry(List<DocumentExtractor> extractors) {
        this.extractors = List.copyOf(extractors);
    }

    public DocumentExtractor extractorFor(String contentType) {
        String normalized = ContentTypes.normalize(contentType);
        return extractors.stream()
                .filter(extractor -> extractor.supports(normalized))
                .findFirst()
                .orElseThrow(() -> new NonRetryableProcessingException(UNSUPPORTED_CONTENT_TYPE,
                        "Unsupported content type: " + contentType));
    }

    public ExtractedDocument extract(SourceDocument source) {
        ExtractedDocument document = extractorFor(source.mimeType()).extract(source);
        if (document.isBlank()) {
            throw new NonRetryableProcessingException(NO_EXTRACTABLE_TEXT,
                    "No extractable text in " + source.originalName());
        }
        return document;
    }
}
