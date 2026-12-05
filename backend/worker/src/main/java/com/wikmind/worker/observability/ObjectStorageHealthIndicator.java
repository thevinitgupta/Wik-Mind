package com.wikmind.worker.observability;

import com.wikmind.common.storage.ObjectStorageService;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;

@Component
@ConditionalOnBean(ObjectStorageService.class)
public class ObjectStorageHealthIndicator implements HealthIndicator {
    private final ObjectStorageService storage;

    public ObjectStorageHealthIndicator(ObjectStorageService storage) {
        this.storage = storage;
    }

    @Override
    public Health health() {
        try {
            storage.list("wikmind-health");
            return Health.up().build();
        } catch (RuntimeException e) {
            return Health.down(e).build();
        }
    }
}
