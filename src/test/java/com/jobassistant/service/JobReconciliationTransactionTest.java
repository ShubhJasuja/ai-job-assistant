package com.jobassistant.service;

import com.jobassistant.entity.Job;
import com.jobassistant.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@Import(JobSourceIngestionWriter.class)
class JobReconciliationTransactionTest {
    @org.springframework.boot.test.mock.mockito.MockBean JobIngestionLeaseStore leases;
    @Autowired JobSourceIngestionWriter writer;
    @Autowired JobRepository repository;
    @Test void successfulBoardCanCloseItsOwnMissingJobsWithoutClosingAFailedBoard() {
        var old=LocalDateTime.now().minusDays(2);
        var a=repository.saveAndFlush(Job.builder().title("A").company("Example").location("India").source("greenhouse").sourceJobId("a_b:1").lastSeenAt(old).build());
        var b=repository.saveAndFlush(Job.builder().title("B").company("Other").location("India").source("greenhouse").sourceJobId("axb:1").lastSeenAt(old).build());
        assertThat(writer.deactivatePartitionNotSeenSince("greenhouse","a_b",LocalDateTime.now())).isEqualTo(1);
        assertThat(repository.findById(a.getId()).orElseThrow().getIsActive()).isFalse();assertThat(repository.findById(b.getId()).orElseThrow().getIsActive()).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void scheduledCallerNeedsNoExistingTransaction() {
        Job stale = repository.saveAndFlush(Job.builder().title("Old job").company("Example").location("Remote")
                .source("reconciliation-test").sourceJobId("old").isActive(true)
                .lastSeenAt(LocalDateTime.now().minusDays(1)).build());
        try {
            assertThat(writer.deactivateNotSeenSince("reconciliation-test", LocalDateTime.now())).isEqualTo(1);
            assertThat(repository.findById(stale.getId()).orElseThrow().getIsActive()).isFalse();
        } finally {
            repository.deleteById(stale.getId());
        }
    }
}
