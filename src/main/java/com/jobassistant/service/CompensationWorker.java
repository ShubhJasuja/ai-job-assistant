package com.jobassistant.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name={"job-sources.compensation.enabled","job-sources.schedule-enabled"},havingValue="true",matchIfMissing=true)
public class CompensationWorker {
    private final CompensationTaskStore store;
    private final GreenhousePayEnrichment details;
    public CompensationWorker(CompensationTaskStore store,GreenhousePayEnrichment details){this.store=store;this.details=details;}
    @Scheduled(scheduler="compensationScheduler",initialDelayString="${job-sources.compensation.initial-delay-ms:90000}",fixedDelayString="${job-sources.compensation.poll-ms:5000}")
    public void runNext(){
        try{store.claim().ifPresent(task->store.complete(task,details.fetchDetail(task.sourceJobId())));}
        catch(RuntimeException error){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Compensation task deferred ({})",error.getClass().getSimpleName());}
    }
    @Configuration
    static class Scheduling {
        @Bean ThreadPoolTaskScheduler compensationScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(1);scheduler.setThreadNamePrefix("compensation-");scheduler.setDaemon(true);return scheduler;}
    }
}
