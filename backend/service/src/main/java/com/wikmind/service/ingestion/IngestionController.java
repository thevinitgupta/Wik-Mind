package com.wikmind.service.ingestion;

import com.wikmind.service.auth.entity.AuthenticatedUser;
import com.wikmind.service.ingestion.dto.IngestionResponses.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}")
public class IngestionController {
    private final IngestionQueryService service;
    public IngestionController(IngestionQueryService service) { this.service=service; }
    @GetMapping("/sources/{sourceId}/processing")
    public Processing processing(@PathVariable UUID workspaceId,@PathVariable UUID sourceId,
                                 @RequestParam(required=false) UUID versionId,@AuthenticationPrincipal AuthenticatedUser user) {
        return service.processing(workspaceId,sourceId,versionId,user.getUserId());
    }
    @GetMapping("/sources/{sourceId}/chunks")
    public ChunkPage chunks(@PathVariable UUID workspaceId,@PathVariable UUID sourceId,@RequestParam(required=false) UUID versionId,
                            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
                            @AuthenticationPrincipal AuthenticatedUser user) {
        return service.chunks(workspaceId,sourceId,versionId,page,size,user.getUserId());
    }
    @GetMapping("/sources/{sourceId}/knowledge")
    public Knowledge knowledge(@PathVariable UUID workspaceId,@PathVariable UUID sourceId,
                               @RequestParam(required=false) UUID versionId,@AuthenticationPrincipal AuthenticatedUser user) {
        return service.knowledge(workspaceId,sourceId,versionId,user.getUserId());
    }
    @GetMapping("/insights")
    public Insights insights(@PathVariable UUID workspaceId,@AuthenticationPrincipal AuthenticatedUser user) {
        return service.insights(workspaceId,user.getUserId());
    }
}
