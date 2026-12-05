package com.wikmind.service.source.utils;

import com.wikmind.common.processing.ProcessingStage;
import com.wikmind.service.source.entity.Source;
import com.wikmind.service.source.entity.SourceVersion;
import com.wikmind.service.source.entity.dto.ProcessingJobSummary;
import com.wikmind.service.workspace.entity.Workspace;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SourceMapperTest {
    SourceMapper mapper=new SourceMapper();
    @Test void mapsVersionWithoutJob(){var source=source();assertNull(mapper.toResponse(source).latestVersion().stage());}
    @Test void mapsVersionWithJob(){var source=source();UUID id=source.getLatestVersion().getId();
        var job=new ProcessingJobSummary(id,ProcessingStage.CHUNKING,2,3,"X",Instant.now());
        assertEquals(ProcessingStage.CHUNKING,mapper.toResponse(source,Map.of(id,job)).latestVersion().stage());}
    private Source source(){
        var source=mock(Source.class);var version=mock(SourceVersion.class);var workspace=mock(Workspace.class);
        when(source.getLatestVersion()).thenReturn(version);when(source.getWorkspace()).thenReturn(workspace);
        when(source.getId()).thenReturn(UUID.randomUUID());when(workspace.getId()).thenReturn(UUID.randomUUID());
        when(version.getId()).thenReturn(UUID.randomUUID());when(version.getVersionNumber()).thenReturn(1);
        return source;
    }
}
