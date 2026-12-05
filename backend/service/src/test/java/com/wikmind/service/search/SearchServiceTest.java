package com.wikmind.service.search;

import com.wikmind.service.workspace.service.WorkspaceAccessValidator;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SearchServiceTest {
    @Test void degradesToFtsWhenEmbeddingFails(){
        SearchRepository repo=mock(SearchRepository.class); WorkspaceAccessValidator access=mock(WorkspaceAccessValidator.class);
        EmbeddingModel model=mock(EmbeddingModel.class); UUID modelId=UUID.randomUUID();
        when(repo.embeddingDimensions(modelId)).thenReturn(768);
        when(repo.fts(any(),isNull(),anyString(),eq(50))).thenReturn(List.of());
        when(model.call(any())).thenThrow(new IllegalStateException("ollama down"));
        var service=new SearchService(repo,access,model,modelId,50,Duration.ofMillis(50));
        var response=service.search(UUID.randomUUID(),UUID.randomUUID(),"test","hybrid",20,null);
        assertTrue(response.degraded()); assertEquals(List.of(),response.results()); assertTrue(response.tookMs()>=0);
    }
    @Test void validatesQueryModeAndLimit(){
        var repo=mock(SearchRepository.class); var service=new SearchService(repo,mock(WorkspaceAccessValidator.class),
                mock(EmbeddingModel.class),UUID.randomUUID(),50,Duration.ofSeconds(3));
        assertThrows(IllegalArgumentException.class,()->service.search(UUID.randomUUID(),UUID.randomUUID()," ","fts",20,null));
        assertThrows(IllegalArgumentException.class,()->service.search(UUID.randomUUID(),UUID.randomUUID(),"x","bad",20,null));
        assertThrows(IllegalArgumentException.class,()->service.search(UUID.randomUUID(),UUID.randomUUID(),"x","fts",51,null));
    }
}
