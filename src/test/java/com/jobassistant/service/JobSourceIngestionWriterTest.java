package com.jobassistant.service;

import com.jobassistant.entity.Job;
import com.jobassistant.entity.JobSkill;
import com.jobassistant.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobSourceIngestionWriterTest {
    @Test void changedEmployerPostCannotRetainOldUnqueriedPay(){
        var existing=Job.builder().id(42L).source("greenhouse").sourceJobId("board:1").title("Engineer").company("Employer").location("India").salaryDisplay("INR 20,000/month").sourceUpdatedAt(java.time.LocalDateTime.of(2026,10,20,12,0)).build();
        var incoming=Job.builder().source("greenhouse").sourceJobId("board:1").title("Engineer").company("Employer").location("India").sourceUpdatedAt(existing.getSourceUpdatedAt().plusHours(1)).build();
        when(repository.findBySourceAndSourceJobId("greenhouse","board:1")).thenReturn(Optional.of(existing));when(repository.save(any(Job.class))).thenAnswer(i->i.getArgument(0));
        writer.persist("greenhouse",List.of(incoming));assertThat(existing.getSalaryDisplay()).isNull();
    }
    @Test void refreshPersistsPrecisePublicationAndDoesNotEraseUnqueriedGreenhousePay(){
        var publication=java.time.Instant.parse("2026-10-20T12:35:00Z");
        var existing=Job.builder().id(42L).source("greenhouse").sourceJobId("board:1").title("Engineer").company("Employer").location("India").salaryDisplay("INR 20,000/month").build();
        var incoming=Job.builder().source("greenhouse").sourceJobId("board:1").title("Engineer").company("Employer").location("India").publishedAt(publication).postedDate(java.time.LocalDate.of(2026,10,20)).publicationBasis("PUBLISHED").build();
        when(repository.findBySourceAndSourceJobId("greenhouse","board:1")).thenReturn(Optional.of(existing));when(repository.save(any(Job.class))).thenAnswer(i->i.getArgument(0));
        writer.persist("greenhouse",List.of(incoming));assertThat(existing.getPublishedAt()).isEqualTo(publication);assertThat(existing.getSalaryDisplay()).isEqualTo("INR 20,000/month");
        incoming.setCompensationChecked(true);writer.persist("greenhouse",List.of(incoming));assertThat(existing.getSalaryDisplay()).isNull();
    }
    @Mock private JobRepository repository;

    private JobSourceIngestionWriter writer;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        writer = new JobSourceIngestionWriter(repository);
    }

    @Test
    void rerunningRefreshUpdatesExistingRecordWithoutChangingItsIdentity() {
        Job incoming = Job.builder()
                .title("Backend Engineer")
                .company("Example")
                .location("Remote")
                .sourceJobId("board:123")
                .jobSkills(new ArrayList<>(List.of(JobSkill.builder().skill_name("Java").build())))
                .build();
        Job existing = Job.builder()
                .id(42L)
                .title("Backend Engineer")
                .company("Example")
                .location("Office")
                .source("greenhouse")
                .sourceJobId("board:123")
                .jobSkills(new ArrayList<>(List.of(JobSkill.builder().skill_name("Python").build())))
                .build();
        when(repository.findBySourceAndSourceJobId("greenhouse", "board:123"))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(repository.save(any(Job.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var first = writer.persist("greenhouse", List.of(incoming));
        var second = writer.persist("greenhouse", List.of(incoming));

        assertThat(first.added()).isEqualTo(1);
        assertThat(second.added()).isZero();
        assertThat(second.updated()).isEqualTo(1);
        assertThat(existing.getId()).isEqualTo(42L);
        assertThat(existing.getLocation()).isEqualTo("Remote");
        assertThat(existing.getJobSkills()).extracting(JobSkill::getSkill_name).containsExactly("Java");
        verify(repository, times(2)).save(any(Job.class));
    }

    @Test
    void skipsMalformedListingsAndAcceptsAnEmptySource() {
        var empty = writer.persist("greenhouse", List.of());
        var malformed = writer.persist("greenhouse", List.of(Job.builder()
                .title(" ")
                .company("Example")
                .sourceJobId("bad")
                .build()));

        assertThat(empty.successful()).isTrue();
        assertThat(empty.fetched()).isZero();
        assertThat(malformed.skipped()).isEqualTo(1);
        verifyNoInteractions(repository);
    }
}
