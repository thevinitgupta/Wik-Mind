package com.wikmind.service.search;

import com.wikmind.service.common.exceptions.workspace.WorkspaceNotFoundException;
import com.wikmind.service.workspace.service.WorkspaceAccessValidator;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

@Service
public class SearchService {
    private final SearchRepository repository;
    private final WorkspaceAccessValidator access;
    private final EmbeddingModel embeddings;
    private final UUID modelId;
    private final int maxLimit;
    private final Duration timeout;

    public SearchService(SearchRepository repository,WorkspaceAccessValidator access,EmbeddingModel embeddings,
                         @Value("${wikmind.search.embedding-model-id:6f0ecf77-25f1-4a6b-90ae-f6f2dbeedb50}") UUID modelId,
                         @Value("${wikmind.search.max-limit:50}") int maxLimit,
                         @Value("${wikmind.search.embedding-timeout:3s}") Duration timeout) {
        this.repository=repository;this.access=access;this.embeddings=embeddings;this.modelId=modelId;this.maxLimit=maxLimit;this.timeout=timeout;
    }

    @Transactional(readOnly=true)
    public SearchResponses.Response search(UUID workspaceId,UUID userId,String rawQuery,String mode,int limit,UUID sourceId) {
        long start=System.nanoTime();
        access.requireWorkspace(workspaceId,userId);
        String query=rawQuery==null?"":rawQuery.trim();
        if(query.isEmpty()||query.length()>500) throw new IllegalArgumentException("q must contain 1 to 500 characters");
        if(limit<1||limit>maxLimit) throw new IllegalArgumentException("limit must be between 1 and "+maxLimit);
        if(mode==null||!(mode.equalsIgnoreCase("fts")||mode.equalsIgnoreCase("vector")||mode.equalsIgnoreCase("hybrid")))
            throw new IllegalArgumentException("mode must be fts, vector, or hybrid");
        if(sourceId!=null&&!repository.sourceExists(workspaceId,sourceId)) throw new WorkspaceNotFoundException("Source not found");
        String selected=mode.toLowerCase();
        List<SearchRepository.Hit> fts=selected.equals("vector")?List.of():repository.fts(workspaceId,sourceId,query,50);
        List<SearchRepository.Hit> vector=List.of(); boolean degraded=false;
        if(!selected.equals("fts")) {
            try { vector=embedAndSearch(workspaceId,sourceId,query); }
            catch(Exception ex) { degraded=true; if(selected.equals("vector")) fts=repository.fts(workspaceId,sourceId,query,50); }
        }
        var results=SearchSupport.fuse(fts,vector,limit);
        return new SearchResponses.Response(results,selected,degraded,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
    }
    private List<SearchRepository.Hit> embedAndSearch(UUID ws,UUID source,String query) throws Exception {
        int dimensions=repository.embeddingDimensions(modelId);
        ExecutorService executor=Executors.newVirtualThreadPerTaskExecutor();
        try {
            Future<float[]> future=executor.submit(()->embeddings.call(new EmbeddingRequest(List.of(query),
                    EmbeddingOptions.builder().dimensions(dimensions).build())).getResult().getOutput());
            float[] vector=future.get(timeout.toMillis(),TimeUnit.MILLISECONDS);
            if(vector.length!=dimensions) throw new IllegalStateException("Embedding dimension mismatch");
            return repository.vector(ws,source,vector,modelId,dimensions,50);
        } finally { executor.close(); }
    }
}
