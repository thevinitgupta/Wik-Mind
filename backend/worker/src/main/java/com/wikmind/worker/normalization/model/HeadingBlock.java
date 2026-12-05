package com.wikmind.worker.normalization.model;

public record HeadingBlock(String text, int level, int pageStart, int pageEnd, int charStart, int charEnd)
        implements Block {
}
