package com.wikmind.worker.chunking;

import java.util.List;
import java.util.UUID;

public record DocumentChunk(
        UUID id,
        int chunkIndex,
        String strategy,
        List<String> sectionPath,
        ChunkType chunkType,
        String content,
        int pageStart,
        int pageEnd,
        int charStart,
        int charEnd,
        int tokenCount,
        String contentHash
) {
    public DocumentChunk {
        sectionPath = List.copyOf(sectionPath);
    }
}
