package com.wikmind.service.workspace.service;

import com.wikmind.service.common.exceptions.workspace.WorkspaceActionDeniedException;
import com.wikmind.service.common.exceptions.workspace.WorkspaceNotFoundException;
import com.wikmind.service.common.exceptions.workspace.ResourceNotFoundException;
import com.wikmind.service.source.entity.Source;
import com.wikmind.service.source.repository.SourceRepository;
import com.wikmind.service.workspace.entity.Workspace;
import com.wikmind.service.workspace.repository.WorkspaceRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class WorkspaceAccessValidator {
    private final WorkspaceRepository workspaceRepository;
    private final SourceRepository sourceRepository;

    public WorkspaceAccessValidator(WorkspaceRepository workspaceRepository, SourceRepository sourceRepository) {
        this.workspaceRepository = workspaceRepository;
        this.sourceRepository = sourceRepository;
    }

    public Workspace requireWorkspace(UUID workspaceId, UUID userId) {
        Workspace workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceNotFoundException("Workspace " + workspaceId + " was not found"));
        assertWorkspaceAccess(workspace, userId);
        return workspace;
    }

    public void assertWorkspaceAccess(Workspace workspace, UUID userId) {
        if (!workspace.getOwner().getId().equals(userId)) {
            throw new WorkspaceActionDeniedException("Unauthorized workspace access: " + workspace.getId());
        }
    }

    public Source requireSource(UUID workspaceId, UUID sourceId, UUID userId) {
        requireWorkspace(workspaceId, userId);
        return sourceRepository.findById(sourceId)
                .filter(source -> source.getWorkspace().getId().equals(workspaceId))
                .orElseThrow(() -> new ResourceNotFoundException("Source " + sourceId + " was not found in workspace"));
    }
}
