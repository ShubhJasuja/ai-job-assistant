package com.jobassistant.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "job-sources.schedule-enabled", havingValue = "true", matchIfMissing = true)
public class JobSourceRefreshSchedule {
    private final JobRefreshQueue queue;

    public JobSourceRefreshSchedule(JobRefreshQueue queue) {
        this.queue = queue;
    }

    @Scheduled(
            scheduler="ingestionScheduler",
            initialDelayString = "${job-sources.initial-delay-ms:60000}",
            fixedDelayString = "${job-sources.scheduler-poll-ms:300000}")
    public void refreshConfiguredSources() {
        queue.scheduleDue();
    }
}
