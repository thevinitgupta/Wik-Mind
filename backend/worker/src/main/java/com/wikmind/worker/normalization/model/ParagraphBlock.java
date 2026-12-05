package com.wikmind.worker.normalization.model;

public record ParagraphBlock(String text, int pageStart, int pageEnd, int charStart, int charEnd)
        implements Block {
}
