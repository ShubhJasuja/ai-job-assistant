package com.jobassistant.service.assistance;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

@Component
public class ApplicationTaskScheduler {
    private final ApplicationPreparationService applications;
    private final ApplicationAssistanceProperties properties;
    public ApplicationTaskScheduler(ApplicationPreparationService applications,ApplicationAssistanceProperties properties){this.applications=applications;this.properties=properties;}
    @Scheduled(scheduler="applicationExecutionScheduler",fixedDelayString="${application-assistance.poll-ms:1500}")
    public void execute(){if(properties.isExecuteTasks()&&properties.isEnabled())applications.processNextTask();}
    @Configuration static class Scheduling {
        @Bean(name="taskScheduler") ThreadPoolTaskScheduler defaultScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(1);scheduler.setThreadNamePrefix("scheduled-maintenance-");scheduler.setDaemon(true);return scheduler;}
        @Bean ThreadPoolTaskScheduler applicationExecutionScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(1);scheduler.setThreadNamePrefix("application-execution-");scheduler.setDaemon(true);scheduler.setWaitForTasksToCompleteOnShutdown(false);return scheduler;}
    }
}
