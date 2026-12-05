package com.wikmind.worker.normalization.model;

public sealed interface Block permits HeadingBlock, ParagraphBlock, ListBlock, TableBlock, CodeBlock {
    String text();
    int pageStart();
    int pageEnd();
    int charStart();
    int charEnd();
}
