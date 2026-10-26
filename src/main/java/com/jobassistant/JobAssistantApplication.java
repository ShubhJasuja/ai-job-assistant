package com.jobassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JobAssistantApplication {
    public static void main(String[] args) {
        if(args.length==1&&"--application-browser-worker".equals(args[0])) {
            com.jobassistant.service.assistance.ApplicationBrowserWorker.run();
            return;
        }
        SpringApplication.run(JobAssistantApplication.class, args);
    }
}
