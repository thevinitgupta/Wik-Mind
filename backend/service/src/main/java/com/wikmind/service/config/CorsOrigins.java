package com.wikmind.service.config;

import java.util.Arrays;
import java.util.List;

public final class CorsOrigins {
    private CorsOrigins(){}
    public static List<String> parse(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).filter(origin -> !origin.isEmpty()).distinct().toList();
    }
}
