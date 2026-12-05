package com.wikmind.worker.normalization.model;

public record ListBlock(String text, int pageStart, int pageEnd, int charStart, int charEnd)
        implements Block {
}
