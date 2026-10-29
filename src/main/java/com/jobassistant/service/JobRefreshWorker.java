package com.jobassistant.service;

import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.concurrent.*;

@Component
public class JobRefreshWorker {
    private final JobRefreshQueue queue;private final JobRefreshService refresh;
    public JobRefreshWorker(JobRefreshQueue queue,JobRefreshService refresh){this.queue=queue;this.refresh=refresh;}
    @Scheduled(scheduler="ingestionScheduler",initialDelayString="${job-sources.queue-initial-delay-ms:5000}",fixedDelay=5000)
    public void run(){
        var claim=queue.claim().orElse(null);if(claim==null)return;
        try(var heartbeat=Executors.newSingleThreadScheduledExecutor()){
            var renewal=heartbeat.scheduleAtFixedRate(()->{try{queue.renew(claim);}catch(RuntimeException unavailable){/* The durable lease expires and another worker can recover. */}},30,30,TimeUnit.SECONDS);
            try{queue.finish(claim,claim.dueOnly()?refresh.refreshDue():refresh.refresh(),false);}
            catch(org.springframework.web.server.ResponseStatusException overlap){queue.finish(claim,null,overlap.getStatusCode().value()==409);}
            catch(RuntimeException failure){queue.finish(claim,null,false);}
            finally{renewal.cancel(false);}
        }
    }
    @org.springframework.context.annotation.Configuration(proxyBeanMethods=false)
    static class Scheduling {
        @org.springframework.context.annotation.Bean
        org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler ingestionScheduler(){var scheduler=new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();scheduler.setPoolSize(2);scheduler.setThreadNamePrefix("ingestion-");scheduler.setDaemon(true);scheduler.setWaitForTasksToCompleteOnShutdown(false);return scheduler;}
    }
}
