package com.wikmind.service.search;

import com.wikmind.service.auth.entity.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}")
public class SearchController {
    private final SearchService service;
    public SearchController(SearchService service){this.service=service;}
    @GetMapping("/search")
    public SearchResponses.Response search(@PathVariable UUID workspaceId,@RequestParam String q,
                                          @RequestParam(defaultValue="hybrid") String mode,
                                          @RequestParam(defaultValue="20") int limit,
                                          @RequestParam(required=false) UUID sourceId,
                                          @AuthenticationPrincipal AuthenticatedUser user) {
        return service.search(workspaceId,user.getUserId(),q,mode,limit,sourceId);
    }
}
