package com.jobassistant.service;

import com.jobassistant.entity.JobSourceSync;
import com.jobassistant.repository.JobSourceSyncRepository;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobSourceHealthRegistryTest {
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
