package com.wikmind.worker.extraction;

import com.wikmind.worker.storage.SourceDocument;

public interface DocumentExtractor {

    /**
     * @param contentType normalized (lowercase, no parameters) mime type
     */
    boolean supports(String contentType);

    ExtractedDocument extract(SourceDocument source);
}
