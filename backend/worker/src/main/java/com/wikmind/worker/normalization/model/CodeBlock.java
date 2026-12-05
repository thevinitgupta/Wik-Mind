package com.wikmind.worker.normalization.model;

public record CodeBlock(String text, String language, int pageStart, int pageEnd, int charStart, int charEnd)
        implements Block {
}
