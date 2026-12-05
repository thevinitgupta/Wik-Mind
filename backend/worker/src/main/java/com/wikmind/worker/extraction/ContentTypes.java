package com.wikmind.worker.extraction;

import java.util.Locale;

public final class ContentTypes {

    public static final String PDF = "application/pdf";
    public static final String TEXT = "text/plain";
    public static final String MARKDOWN = "text/markdown";

    private ContentTypes() {
    }

    /**
     * Lowercases, strips parameters ({@code ; charset=...}) and maps aliases to canonical types.
     */
    public static String normalize(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semicolon = contentType.indexOf(';');
        String base = (semicolon >= 0 ? contentType.substring(0, semicolon) : contentType)
                .trim().toLowerCase(Locale.ROOT);
        return "text/x-markdown".equals(base) ? MARKDOWN : base;
    }
}
