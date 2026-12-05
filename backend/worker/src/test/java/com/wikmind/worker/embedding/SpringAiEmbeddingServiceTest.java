package com.wikmind.worker.embedding;

import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SpringAiEmbeddingServiceTest {
    @Test
    void batchesRequestsAndPreservesInputOrder() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        when(model.call(any(EmbeddingRequest.class))).thenAnswer((Answer<EmbeddingResponse>) invocation -> {
            EmbeddingRequest request = invocation.getArgument(0);
            List<Embedding> embeddings = IntStream.range(0, request.getInstructions().size())
                    .mapToObj(index -> new Embedding(new float[]{index, index + .5f}, index))
                    .toList();
            return new EmbeddingResponse(embeddings.reversed());
        });
        var service = new SpringAiEmbeddingService(model, "test-model", 2, 2);

        var result = service.embed(List.of("one", "two", "three"));

        assertThat(result).hasSize(3);
        assertThat(result).allSatisfy(value -> {
            assertThat(value.model()).isEqualTo("test-model");
            assertThat(value.dimensions()).isEqualTo(2);
        });
        verify(model, times(2)).call(any(EmbeddingRequest.class));
    }

    @Test
    void rejectsEveryDimensionMismatch() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        when(model.call(any())).thenReturn(new EmbeddingResponse(List.of(new Embedding(new float[]{1}, 0))));

        assertThatThrownBy(() -> new SpringAiEmbeddingService(model, "test-model", 32, 2)
                .embed(List.of("bad")))
                .isInstanceOf(EmbeddingDimensionMismatchException.class)
                .hasMessageContaining("EMBEDDING_DIMENSION_MISMATCH");
    }
}
