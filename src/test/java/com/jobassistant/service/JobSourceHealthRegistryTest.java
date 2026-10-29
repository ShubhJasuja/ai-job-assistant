package com.jobassistant.service;

import com.jobassistant.entity.JobSourceSync;
import com.jobassistant.repository.JobSourceSyncRepository;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobSourceHealthRegistryTest {
    @Test void anotherReplicaSeesPersistedHealthAndContinuesTheSharedFailureCount(){
        var repository=mock(JobSourceSyncRepository.class);var saved=new java.util.HashMap<String,JobSourceSync>();
        when(repository.findAll()).thenAnswer(call->List.copyOf(saved.values()));when(repository.findById(anyString())).thenAnswer(call->java.util.Optional.ofNullable(saved.get(call.getArgument(0))));when(repository.save(any(JobSourceSync.class))).thenAnswer(call->{JobSourceSync value=call.getArgument(0);saved.put(value.getSource(),value);return value;});
        var first=new JobSourceHealthRegistry();first.restore(repository);var second=new JobSourceHealthRegistry();second.restore(repository);
        first.recordFailure("greenhouse","Timeout");second.recordFailure("greenhouse","Timeout");assertThat(first.snapshot().get("greenhouse").consecutiveFailures()).isEqualTo(2);
        second.recordSuccess("greenhouse");assertThat(first.snapshot().get("greenhouse").status()).isEqualTo("UP");
    }
    @Test void restoredFailuresRetryEarlierWhileDisabledSourcesKeepTheirCadence(){
        var repository=mock(JobSourceSyncRepository.class);Instant previous=Instant.now().minusSeconds(1200);
        when(repository.findAll()).thenReturn(List.of(
            new JobSourceSync("disabled","DISABLED",0,previous,null,null),
            new JobSourceSync("failed","DOWN",1,previous,null,"Timeout"),
            new JobSourceSync("healthy","UP",0,previous,previous,null)));
        var health=new JobSourceHealthRegistry();health.restore(repository);
        assertThat(health.due("disabled",21_600_000)).isFalse();
        assertThat(health.due("healthy",21_600_000)).isFalse();
        assertThat(health.due("failed",21_600_000)).isTrue();
        health.recordSuccess("failed");assertThat(health.due("failed",21_600_000)).isFalse();
        verify(repository).save(any(JobSourceSync.class));
    }
}
