package com.jobassistant.service;

import com.jobassistant.dto.JobRefreshSummary;
import com.jobassistant.dto.JobSourceRefreshSummary;
import com.jobassistant.entity.Job;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;

@Service
public class JobRefreshService {
    private static final Logger logger = LoggerFactory.getLogger(JobRefreshService.class);

    private final List<JobSource> sources;
    private final JobSourceIngestionWriter writer;
    private final JobSourceHealthRegistry healthRegistry;
    private final java.util.concurrent.atomic.AtomicBoolean refreshing = new java.util.concurrent.atomic.AtomicBoolean();
    private JobSourceProperties properties=new JobSourceProperties();
    @org.springframework.beans.factory.annotation.Autowired
    public void configure(JobSourceProperties properties){this.properties=properties;}

    public JobRefreshService(List<JobSource> sources, JobSourceIngestionWriter writer,
                             JobSourceHealthRegistry healthRegistry) {
        this.sources = sources;
        this.writer = writer;
        this.healthRegistry = healthRegistry;
        sources.forEach(source -> healthRegistry.register(source.getSourceName()));
    }

    public JobRefreshSummary refresh() {
        return refresh(false);
    }
    public JobRefreshSummary refreshDue() {return refresh(true);}
    private JobRefreshSummary refresh(boolean dueOnly) {
        if (!refreshing.compareAndSet(false, true)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "A job refresh is already running. Try again after it finishes.");
        }
        try {
            return refreshSources(dueOnly);
        } finally {
            refreshing.set(false);
        }
    }

    private JobRefreshSummary refreshSources(boolean dueOnly) {
        int fetchedCount = 0;
        int addedCount = 0;
        int updatedCount = 0;
        int skippedCount = 0;
        List<JobSourceRefreshSummary> sourceSummaries = new ArrayList<>();
        for (JobSource source : sources) {
            if(dueOnly&&!healthRegistry.due(source.getSourceName(),properties.intervalFor(source.getSourceName())))continue;
            LocalDateTime refreshStartedAt = LocalDateTime.now();
            JobSourceFetchResult fetchResult;
            try {
                if(source.maximumObservationAgeDays()>0){int expired=writer.deactivateNotSeenSince(source.getSourceName(),LocalDateTime.now().minusDays(source.maximumObservationAgeDays()));if(expired>0)logger.info("Quarantined {} unverified search snapshots from source {}",expired,source.getSourceName());}
                fetchResult = source.fetchResult();
            } catch (RuntimeException exception) {
                healthRegistry.recordFailure(source.getSourceName(), failureType(exception));
                logger.error("Job source {} failed ({}); continuing with remaining sources",
                        source.getSourceName(), failureType(exception));
                sourceSummaries.add(new JobSourceRefreshSummary(
                        source.getSourceName(), 0, 0, 0, 0, false));
                continue;
            }
            if (fetchResult == null || fetchResult.jobs() == null) {
                healthRegistry.recordFailure(source.getSourceName(), "NullResult");
                logger.error("Job source {} returned no result (null); continuing with remaining sources",
                        source.getSourceName());
                sourceSummaries.add(new JobSourceRefreshSummary(
                        source.getSourceName(), 0, 0, 0, 0, false));
                continue;
            }
            List<Job> fetched = fetchResult.jobs();
            fetchedCount += fetched.size();
            try {
                JobSourceRefreshSummary sourceSummary = writer.persist(source.getSourceName(), fetched);
                boolean successful = sourceSummary.successful()
                        && (!fetchResult.configured() || fetchResult.complete());
                if (!fetchResult.configured()) {
                    healthRegistry.recordDisabled(source.getSourceName());
                    // An intentionally disabled connector is not a failed source and is never reconciled.
                } else if (!sourceSummary.successful()) {
                    healthRegistry.recordFailure(source.getSourceName(), "PersistenceFailed");
                } else if (!fetchResult.complete()) {
                    for(String partition:fetchResult.completePartitions()) writer.deactivatePartitionNotSeenSince(source.getSourceName(),partition,refreshStartedAt);
                    healthRegistry.recordIncomplete(source.getSourceName());
                    logger.warn("Job source {} returned an incomplete refresh; stale listings were kept active",
                            source.getSourceName());
                } else {
                    int deactivated = writer.deactivateNotSeenSince(
                            source.getSourceName(), fetchResult.reconciliationWindowDays()>0?LocalDateTime.now().minusDays(fetchResult.reconciliationWindowDays()):refreshStartedAt);
                    if(deactivated>0&&fetchResult.reconciliationWindowDays()>0){logger.info("Quarantined {} stale search observations from source {}",deactivated,source.getSourceName());}
                    else if (deactivated > 0) {
                        logger.info("Deactivated {} listings no longer present in complete source {} refresh",
                                deactivated, source.getSourceName());
                    }
                    healthRegistry.recordSuccess(source.getSourceName());
                }
                sourceSummaries.add(new JobSourceRefreshSummary(
                        sourceSummary.source(), sourceSummary.fetched(), sourceSummary.added(),
                        sourceSummary.updated(), sourceSummary.skipped(), successful));
                addedCount += sourceSummary.added();
                updatedCount += sourceSummary.updated();
                skippedCount += sourceSummary.skipped();
            } catch (RuntimeException exception) {
                healthRegistry.recordFailure(source.getSourceName(), failureType(exception));
                logger.error("Could not persist listings from source {} ({})",
                        source.getSourceName(), failureType(exception));
                sourceSummaries.add(new JobSourceRefreshSummary(
                        source.getSourceName(), fetched.size(), 0, 0, fetched.size(), false));
                skippedCount += fetched.size();
            }
        }
        return new JobRefreshSummary(fetchedCount, addedCount, updatedCount, skippedCount, sourceSummaries);
    }

    private String failureType(RuntimeException exception) {
        if(exception instanceof JoobleJobSource.SourceFailure safe)return safe.type();
        if (exception instanceof org.springframework.web.client.RestClientResponseException responseException) {
            return "HTTP " + responseException.getStatusCode().value();
        }
        return exception.getClass().getSimpleName();
    }
}
