package com.wikmind.worker.extraction;

import com.wikmind.worker.storage.SourceDocument;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class TextDocumentExtractor implements DocumentExtractor {

    static final String PARSER = "wikmind-text";
    static final String PARSER_VERSION = "1";

    @Override
    public boolean supports(String contentType) {
        return ContentTypes.TEXT.equals(contentType);
    }

    @Override
    public ExtractedDocument extract(SourceDocument source) {
        TextDecoder.Decoded decoded = TextDecoder.decode(source.file());
        List<String> warnings = new ArrayList<>();
        if (decoded.fallback()) {
            warnings.add("Invalid UTF-8; decoded as " + decoded.charset().name());
        }
        return new ExtractedDocument(
                source.originalName(),
                ContentTypes.TEXT,
                List.of(new ExtractedPage(1, decoded.text())),
                decoded.text(),
                null,
                null,
                Map.of("parser", PARSER, "parserVersion", PARSER_VERSION, "charset", decoded.charset().name()),
                warnings);
    }
}
