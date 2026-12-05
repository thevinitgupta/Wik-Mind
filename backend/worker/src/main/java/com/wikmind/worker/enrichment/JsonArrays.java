package com.wikmind.worker.enrichment;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;

final class JsonArrays {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private JsonArrays() {
    }

    static String asJson(List<String> values) {
        return MAPPER.writeValueAsString(values == null ? List.of() : values);
    }
}
