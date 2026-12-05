package com.wikmind.worker.ai;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PromptTemplates {
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private PromptTemplates() {
    }

    public static String load(String path) {
        return CACHE.computeIfAbsent(path, key -> {
            try (var input = new ClassPathResource(key).getInputStream()) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to load prompt " + key, e);
            }
        });
    }
}
