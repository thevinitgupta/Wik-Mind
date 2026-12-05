package com.wikmind.worker.processing.stage;

import com.wikmind.worker.normalization.model.HeadingBlock;
import com.wikmind.worker.normalization.model.ParagraphBlock;
import com.wikmind.worker.normalization.model.Section;
import com.wikmind.worker.normalization.model.StructuredDocument;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StructuredDocumentArtifactTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void roundTripsPolymorphicBlocksThroughStableArtifactShape() {
        StructuredDocument source = new StructuredDocument("Guide", List.of(new Section(List.of("Intro"), 1,
                List.of(new HeadingBlock("Intro", 1, 1, 1, 0, 5),
                        new ParagraphBlock("Body", 1, 1, 6, 10)))),
                Map.of("structure_source", "ast"));

        byte[] json = mapper.writeValueAsBytes(StructuredDocumentArtifact.from(source));
        StructuredDocument restored = mapper.readValue(json, StructuredDocumentArtifact.class).toModel();

        assertThat(restored).isEqualTo(source);
    }
}
