package com.wikmind.service.ingestion;

import com.wikmind.service.ingestion.dto.IngestionResponses.*;
import com.wikmind.service.workspace.service.WorkspaceAccessValidator;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IngestionQueryServiceTest {
    @Test void derivesFailedTimelineAndUsesConfiguredMaximum(){
        var repo=mock(IngestionQueryRepository.class);var access=mock(WorkspaceAccessValidator.class);
        UUID ws=UUID.randomUUID(),source=UUID.randomUUID(),version=UUID.randomUUID(),user=UUID.randomUUID();
        when(repo.resolveVersion(ws,source,null)).thenReturn(new Version(version,1,"FAILED"));
        when(repo.job(version)).thenReturn(new Job("FAILED","EMBEDDING",2,0,Instant.now(),null,Instant.now(),null,"AI_ERROR","bad"));
        when(repo.counts(ws,version)).thenReturn(new Counts(4,3,2,1,1,0,0));
        var result=new IngestionQueryService(repo,access,5).processing(ws,source,null,user);
        assertEquals("DONE",result.stages().get(0).state());assertEquals("FAILED",result.stages().get(2).state());
        assertEquals(5,result.job().maxAttempts());
    }
    @Test void marksPageLimitAboveContractInvalid(){
        var service=new IngestionQueryService(mock(IngestionQueryRepository.class),mock(WorkspaceAccessValidator.class),3);
        assertThrows(IllegalArgumentException.class,()->service.chunks(UUID.randomUUID(),UUID.randomUUID(),null,0,51,UUID.randomUUID()));
    }
}
