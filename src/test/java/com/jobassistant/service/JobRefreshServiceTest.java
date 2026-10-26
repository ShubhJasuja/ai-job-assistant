package com.jobassistant.service;

import com.jobassistant.entity.Job;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobRefreshServiceTest {

    @Mock private JobSource source;
    @Mock private JobSourceIngestionWriter writer;
    private JobSourceHealthRegistry healthRegistry;
    private JobRefreshService service;
    @Test void boundedSearchSnapshotsUseTheirObservationWindowInsteadOfClosingEveryUnseenJob(){
        when(source.maximumObservationAgeDays()).thenReturn(14);org.mockito.Mockito.doReturn(new JobSourceFetchResult(List.of(),true,true,java.util.Set.of(),14)).when(source).fetchResult();
        when(writer.persist("greenhouse",List.of())).thenReturn(new com.jobassistant.dto.JobSourceRefreshSummary("greenhouse",0,0,0,0,true));
        service.refresh();var cutoff=org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);org.mockito.Mockito.verify(writer,org.mockito.Mockito.times(2)).deactivateNotSeenSince(org.mockito.ArgumentMatchers.eq("greenhouse"),cutoff.capture());assertThat(cutoff.getAllValues()).allSatisfy(time->assertThat(time).isBefore(java.time.LocalDateTime.now().minusDays(13)).isAfter(java.time.LocalDateTime.now().minusDays(15)));
    }

    @BeforeEach
    void setUp() {
        healthRegistry = new JobSourceHealthRegistry();
        when(source.getSourceName()).thenReturn("greenhouse");
        org.mockito.Mockito.lenient().when(source.fetchResult()).thenAnswer(invocation ->
                new JobSourceFetchResult(source.fetch(), true));
        service = new JobRefreshService(List.of(source), writer, healthRegistry);
    }

    @Test
    void rejectsOverlappingRefreshAndReleasesGuardAfterFailure() {
        org.mockito.Mockito.doAnswer(invocation -> {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.refresh())
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .hasMessageContaining("409");
            throw new IllegalStateException("Feed unavailable");
        }).when(source).fetchResult();
        assertThat(service.refresh().fetched()).isZero();
        assertThat(service.refresh().fetched()).isZero();
        org.mockito.Mockito.verify(source, org.mockito.Mockito.times(2)).fetchResult();
    }

    @Test
    void refreshAddsThenUpdatesTheSameSourceListing() {
        Job incoming = Job.builder().title("Backend Engineer").company("Example")
                .sourceJobId("stripe:123").build();
        when(source.fetch()).thenReturn(List.of(incoming));
        when(writer.persist("greenhouse", List.of(incoming)))
                .thenReturn(new com.jobassistant.dto.JobSourceRefreshSummary("greenhouse", 1, 1, 0, 0, true),
                        new com.jobassistant.dto.JobSourceRefreshSummary("greenhouse", 1, 0, 1, 0, true));

        var firstRefresh = service.refresh();
        var secondRefresh = service.refresh();

        assertThat(firstRefresh.added()).isEqualTo(1);
        assertThat(secondRefresh.added()).isZero();
        assertThat(secondRefresh.updated()).isEqualTo(1);
    }

    @Test
    void emptySourceIsSuccessfulAndAddsNothing() {
        when(source.fetch()).thenReturn(List.of());
        when(writer.persist("greenhouse", List.of()))
                .thenReturn(new com.jobassistant.dto.JobSourceRefreshSummary("greenhouse", 0, 0, 0, 0, true));

        var summary = service.refresh();

        assertThat(summary.fetched()).isZero();
        assertThat(summary.added()).isZero();
        assertThat(summary.sources()).singleElement().satisfies(result -> {
            assertThat(result.successful()).isTrue();
            assertThat(result.fetched()).isZero();
        });
    }

    @Test
    void unavailableSourceIsReportedAndDoesNotStopOtherSources() {
        JobSource healthySource = org.mockito.Mockito.mock(JobSource.class);
        when(healthySource.getSourceName()).thenReturn("lever");
        when(healthySource.fetchResult()).thenAnswer(invocation ->
                new JobSourceFetchResult(healthySource.fetch(), true));
        when(source.fetch()).thenThrow(new IllegalStateException("unavailable"));
        Job incoming = Job.builder().title("Backend Engineer").company("Example")
                .sourceJobId("lever:123").build();
        when(healthySource.fetch()).thenReturn(List.of(incoming));
        when(writer.persist("lever", List.of(incoming)))
                .thenReturn(new com.jobassistant.dto.JobSourceRefreshSummary(
                        "lever", 1, 1, 0, 0, true));
        service = new JobRefreshService(List.of(source, healthySource), writer, healthRegistry);

        var summary = service.refresh();

        assertThat(summary.sources()).hasSize(2);
        assertThat(summary.sources().get(0).successful()).isFalse();
        assertThat(summary.sources().get(0).source()).isEqualTo("greenhouse");
        assertThat(summary.sources().get(1).successful()).isTrue();
        assertThat(summary.added()).isEqualTo(1);
        assertThat(healthRegistry.snapshot().get("greenhouse").status()).isEqualTo("DOWN");
        assertThat(healthRegistry.snapshot().get("lever").status()).isEqualTo("UP");
    }

    @Test
    void incompleteRefreshDoesNotTriggerStaleListingCleanup() {
        org.mockito.Mockito.doReturn(new JobSourceFetchResult(List.of(), false))
                .when(source).fetchResult();
        when(writer.persist("greenhouse", List.of()))
                .thenReturn(new com.jobassistant.dto.JobSourceRefreshSummary(
                        "greenhouse", 0, 0, 0, 0, true));

        var summary = service.refresh();

        assertThat(summary.sources()).singleElement().satisfies(result -> {
            assertThat(result.successful()).isFalse();
        });
        assertThat(healthRegistry.snapshot().get("greenhouse").status()).isEqualTo("DEGRADED");
        org.mockito.Mockito.verify(writer, org.mockito.Mockito.never())
                .deactivateNotSeenSince(org.mockito.ArgumentMatchers.eq("greenhouse"),
                        org.mockito.ArgumentMatchers.any());
    }
}
