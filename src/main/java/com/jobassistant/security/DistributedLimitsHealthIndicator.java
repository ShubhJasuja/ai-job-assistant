package com.jobassistant.security;

import org.springframework.boot.actuate.health.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;

@Component("distributedLimitsHealthIndicator")
@ConditionalOnProperty(name="request-limits.distributed-enabled",havingValue="true")
public class DistributedLimitsHealthIndicator implements HealthIndicator {
    private final StringRedisTemplate redis;
    public DistributedLimitsHealthIndicator(StringRedisTemplate redis){this.redis=redis;}
    @Override public Health health(){try{redis.opsForValue().set("pathwise:limits:health","1",Duration.ofSeconds(10));return Health.up().build();}catch(Exception unavailable){return Health.down().build();}}
}
