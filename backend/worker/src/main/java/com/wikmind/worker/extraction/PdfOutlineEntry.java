package com.wikmind.worker.extraction;

/**
 * A PDF bookmark resolved to the 1-based page it points to.
 */
public record PdfOutlineEntry(String title, int level, int pageNumber) {
}
