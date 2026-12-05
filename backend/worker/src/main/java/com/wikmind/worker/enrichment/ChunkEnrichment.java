package com.wikmind.worker.enrichment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChunkEnrichment(
        @NotBlank @Size(max = 600) String summary,
        @Size(min = 1, max = 12) List<String> keywords,
        @Size(max = 5) List<String> hypotheticalQuestions
) {
}
