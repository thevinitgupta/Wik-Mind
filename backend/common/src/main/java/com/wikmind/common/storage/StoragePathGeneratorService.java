package com.wikmind.common.storage;

import java.util.Locale;
import java.util.UUID;

public class StoragePathGeneratorService {

    public String source(UUID workspaceId, UUID sourceId, String filename) {
        String extension = getExtension(filename);

        if (extension.isBlank()) {
            return String.format("workspaces/%s/sources/%s/original", workspaceId, sourceId);
        }

        return String.format("workspaces/%s/sources/%s/original.%s", workspaceId, sourceId, extension);
    }

    public String derived(UUID workspaceId, UUID sourceVersionId, String filename) {
        if (filename == null || filename.isBlank() || filename.contains("/") || filename.contains("\\")
                || filename.equals(".") || filename.equals("..")) {
            throw new IllegalArgumentException("Derived artifact filename must be a simple filename");
        }
        return String.format("workspaces/%s/sources/%s/derived/%s", workspaceId, sourceVersionId, filename);
    }

    private String getExtension(String filename) {
        if (filename == null) {
            return "";
        }

        int lastDot = filename.lastIndexOf('.');

        if (lastDot == -1 || lastDot == filename.length() - 1) {
            return "";
        }

        String extension = filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
        // The extension becomes part of the object key, so only allow short alphanumeric values.
        return extension.matches("[a-z0-9]{1,10}") ? extension : "";
    }
}