package com.wikmind.worker.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiResultCacheKeyTest {
    @Test
    void includesAllCostAndOutputDimensions() {
        String baseline = AiResultCacheKey.forContent("enrichment", "model", "v1", "hash");
        assertThat(baseline).hasSize(64);
        assertThat(AiResultCacheKey.forContent("knowledge", "model", "v1", "hash")).isNotEqualTo(baseline);
        assertThat(AiResultCacheKey.forContent("enrichment", "other", "v1", "hash")).isNotEqualTo(baseline);
        assertThat(AiResultCacheKey.forContent("enrichment", "model", "v2", "hash")).isNotEqualTo(baseline);
    }
}
