package com.wikmind.worker.normalization.model;

import java.util.List;
import java.util.Map;

public record StructuredDocument(String title, List<Section> sections, Map<String, Object> metadata) {
    public StructuredDocument {
        sections = List.copyOf(sections);
        metadata = Map.copyOf(metadata);
    }
}
