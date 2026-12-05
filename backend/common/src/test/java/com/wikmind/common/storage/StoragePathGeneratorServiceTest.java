package com.wikmind.common.storage;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class StoragePathGeneratorServiceTest {

    private static final UUID WS = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SV = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final String BASE = "workspaces/" + WS + "/sources/" + SV + "/original";

    private final StoragePathGeneratorService generator = new StoragePathGeneratorService();

    @Test
    void usesLowercasedExtensionOfOriginalFilename() {
        assertThat(generator.source(WS, SV, "Report.Final.PDF")).isEqualTo(BASE + ".pdf");
    }

    @Test
    void omitsExtensionWhenMissingOrUnsafe() {
        assertThat(generator.source(WS, SV, null)).isEqualTo(BASE);
        assertThat(generator.source(WS, SV, "README")).isEqualTo(BASE);
        assertThat(generator.source(WS, SV, "notes.")).isEqualTo(BASE);
        assertThat(generator.source(WS, SV, "evil.md/../x")).isEqualTo(BASE);
    }

    @Test
    void derivesSimpleArtifactKeyUnderSourceVersion() {
        assertThat(generator.derived(WS, SV, "structured-v1.json"))
                .isEqualTo("workspaces/" + WS + "/sources/" + SV + "/derived/structured-v1.json");
        assertThatIllegalArgumentException().isThrownBy(() -> generator.derived(WS, SV, "../other.json"));
    }
}
