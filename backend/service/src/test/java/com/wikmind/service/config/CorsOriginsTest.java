package com.wikmind.service.config;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
class CorsOriginsTest {
    @Test void parsesCommaSeparatedOrigins(){assertEquals(List.of("http://localhost:3000","https://app.example"),
            CorsOrigins.parse(" http://localhost:3000, https://app.example, "));}
}
