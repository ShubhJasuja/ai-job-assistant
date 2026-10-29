package com.jobassistant.service;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;

@Component
public class NotificationWorker {
    private final NotificationService notifications;
    public NotificationWorker(NotificationService notifications){this.notifications=notifications;}
    @Scheduled(scheduler="notificationScheduler",initialDelayString="${notifications.initial-delay-ms:60000}",fixedDelayString="${notifications.interval-ms:60000}")
    public void run(){for(Long owner:notifications.due())try{notifications.process(owner);}catch(RuntimeException unavailable){notifications.failed(owner);}}
    @org.springframework.context.annotation.Configuration(proxyBeanMethods=false)
    static class Scheduling {
        @org.springframework.context.annotation.Bean
        org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler notificationScheduler(){var scheduler=new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();scheduler.setPoolSize(1);scheduler.setThreadNamePrefix("notifications-");scheduler.setDaemon(true);scheduler.setWaitForTasksToCompleteOnShutdown(false);return scheduler;}
    }
}
