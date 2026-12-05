package com.wikmind.worker.normalization.model;

import java.util.List;
import java.util.Map;

public record NormalizedDocument(
        String filename,
        String contentType,
        List<NormalizedPage> pages,
        String text,
        Integer pageCount,
        Object nativeStructure,
        Map<String, Object> metadata,
        List<String> warnings
) {
    public NormalizedDocument {
        pages = List.copyOf(pages);
        metadata = Map.copyOf(metadata);
        warnings = List.copyOf(warnings);
    }
}
