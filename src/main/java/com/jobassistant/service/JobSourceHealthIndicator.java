package com.jobassistant.service;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component
public class JobSourceHealthIndicator implements HealthIndicator {
    private final JobSourceHealthRegistry healthRegistry;

    public JobSourceHealthIndicator(JobSourceHealthRegistry healthRegistry) {
        this.healthRegistry = healthRegistry;
    }

    @Override
    public Health health() {
        return Health.up()
                .withDetail("sources", healthRegistry.snapshot())
                .build();
    }
}
