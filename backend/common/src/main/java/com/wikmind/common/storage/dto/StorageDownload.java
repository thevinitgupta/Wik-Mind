package com.wikmind.common.storage.dto;

import java.io.InputStream;

public record StorageDownload(
        InputStream content,
        StorageMetadata metadata
) {
}
