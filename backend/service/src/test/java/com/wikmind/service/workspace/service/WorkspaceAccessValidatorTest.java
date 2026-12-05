package com.wikmind.service.workspace.service;

import com.wikmind.service.common.exceptions.workspace.WorkspaceActionDeniedException;
import com.wikmind.service.common.exceptions.workspace.WorkspaceNotFoundException;
import com.wikmind.service.source.repository.SourceRepository;
import com.wikmind.service.workspace.entity.Workspace;
import com.wikmind.service.workspace.repository.WorkspaceRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkspaceAccessValidatorTest {
    WorkspaceRepository workspaces=mock(WorkspaceRepository.class);
    SourceRepository sources=mock(SourceRepository.class);
    WorkspaceAccessValidator validator=new WorkspaceAccessValidator(workspaces,sources);

    @Test void rejectsUnknownWorkspace(){ when(workspaces.findById(any())).thenReturn(Optional.empty());
        assertThrows(WorkspaceNotFoundException.class,()->validator.requireWorkspace(UUID.randomUUID(),UUID.randomUUID())); }

    @Test void acceptsOwner(){ var ws=mock(Workspace.class); var owner=mock(com.wikmind.service.users.entity.User.class);
        UUID id=UUID.randomUUID(); when(ws.getOwner()).thenReturn(owner); when(owner.getId()).thenReturn(id);
        when(workspaces.findById(any())).thenReturn(Optional.of(ws)); assertSame(ws,validator.requireWorkspace(UUID.randomUUID(),id)); }

    @Test void rejectsNonOwner(){ var ws=mock(Workspace.class); var owner=mock(com.wikmind.service.users.entity.User.class);
        when(ws.getOwner()).thenReturn(owner); when(owner.getId()).thenReturn(UUID.randomUUID());
        when(workspaces.findById(any())).thenReturn(Optional.of(ws));
        assertThrows(WorkspaceActionDeniedException.class,()->validator.requireWorkspace(UUID.randomUUID(),UUID.randomUUID())); }
}
