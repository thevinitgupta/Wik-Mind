package com.wikmind.worker.embedding;

import java.util.List;

public interface EmbeddingService {
    List<EmbeddingResult> embed(List<String> texts);
}
