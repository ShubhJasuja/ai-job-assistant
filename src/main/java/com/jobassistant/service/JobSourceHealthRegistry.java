package com.jobassistant.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JobSourceHealthRegistry {
    private final ConcurrentHashMap<String, SourceStatus> sources = new ConcurrentHashMap<>();
    private com.jobassistant.repository.JobSourceSyncRepository repository;

    @org.springframework.beans.factory.annotation.Autowired
    public void restore(com.jobassistant.repository.JobSourceSyncRepository repository) {
        this.repository=repository;
        repository.findAll().forEach(s -> sources.put(s.getSource(),new SourceStatus(s.getStatus(),s.getConsecutiveFailures(),s.getLastAttemptAt(),s.getLastSuccessAt(),s.getFailureType())));
    }
    private void persist(String source) {
        SourceStatus s=sources.get(source);
        if(repository!=null&&s!=null)repository.save(new com.jobassistant.entity.JobSourceSync(source,s.status(),s.consecutiveFailures(),s.lastAttemptAt(),s.lastSuccessAt(),s.lastFailureType()));
    }
    public boolean due(String source,long intervalMs) {
        SourceStatus s=sources.get(source);
        if(s==null||s.lastAttemptAt()==null)return true;
        long delay=("UP".equals(s.status())||"DISABLED".equals(s.status()))?intervalMs:Math.min(intervalMs,900_000);
        return !Instant.now().isBefore(s.lastAttemptAt().plusMillis(delay));
    }

    public void register(String source) {
        sources.putIfAbsent(source, new SourceStatus("UNKNOWN", 0, null, null, null));
    }
    private void refresh(String source){if(repository!=null)repository.findById(source).ifPresent(s->sources.put(source,new SourceStatus(s.getStatus(),s.getConsecutiveFailures(),s.getLastAttemptAt(),s.getLastSuccessAt(),s.getFailureType())));}
    public void recordDisabled(String source){refresh(source);sources.compute(source,(name,previous)->new SourceStatus("DISABLED",0,Instant.now(),previous==null?null:previous.lastSuccessAt(),null));persist(source);}

    public void recordSuccess(String source) {
        refresh(source);
        sources.compute(source, (name, previous) ->
                new SourceStatus("UP", 0, Instant.now(), Instant.now(), null));
        persist(source);
    }

    public void recordFailure(String source, String failureType) {
        refresh(source);
        sources.compute(source, (name, previous) -> new SourceStatus(
                "DOWN",
                previous == null ? 1 : previous.consecutiveFailures() + 1,
                Instant.now(),
                previous == null ? null : previous.lastSuccessAt(),
                failureType));
        persist(source);
    }

    public void recordIncomplete(String source) {
        refresh(source);
        sources.compute(source, (name, previous) -> new SourceStatus(
                "DEGRADED",
                previous == null ? 1 : previous.consecutiveFailures() + 1,
                Instant.now(),
                previous == null ? null : previous.lastSuccessAt(),
                "IncompleteRefresh"));
        persist(source);
    }

    public Map<String, SourceStatus> snapshot() {
        var latest=new java.util.HashMap<>(sources);
        if(repository!=null)repository.findAll().forEach(s->latest.put(s.getSource(),new SourceStatus(s.getStatus(),s.getConsecutiveFailures(),s.getLastAttemptAt(),s.getLastSuccessAt(),s.getFailureType())));
        return Map.copyOf(latest);
    }

    public record SourceStatus(
            String status,
            int consecutiveFailures,
            Instant lastAttemptAt,
            Instant lastSuccessAt,
            String lastFailureType) {
    }
}
