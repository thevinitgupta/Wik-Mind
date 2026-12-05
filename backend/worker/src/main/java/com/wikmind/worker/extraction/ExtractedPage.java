package com.wikmind.worker.extraction;

/**
 * @param pageNumber 1-based; text and markdown sources have a single logical page
 */
public record ExtractedPage(int pageNumber, String text) {
}
