package com.jobassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JobAssistantApplication {
    public static void main(String[] args) throws Exception {
        if(java.util.Arrays.asList(args).contains("--resume-pdf-worker-self-check")){com.jobassistant.service.ResumePdfWorker.selfCheck();return;}
        if(java.util.Arrays.asList(args).contains("--resume-pdf-worker")){com.jobassistant.service.ResumePdfWorker.main();return;}
        if(args.length==1&&"--install-application-driver".equals(args[0])){com.jobassistant.service.assistance.ApplicationDriverInstaller.install(java.nio.file.Path.of("/opt/application-driver"));return;}
        if(java.util.Arrays.asList(args).contains("--application-browser-self-check")){com.jobassistant.service.assistance.ApplicationBrowserWorker.selfCheck();return;}
        if(args.length==1&&"--install-application-browser".equals(args[0])){com.microsoft.playwright.CLI.main(new String[]{"install","--with-deps","chromium"});return;}
        if(java.util.Arrays.asList(args).contains("--application-execution-worker")){
            var worker=new SpringApplication(com.jobassistant.service.assistance.ApplicationExecutionWorkerConfiguration.class);
            worker.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);worker.setAdditionalProfiles("application-worker");worker.run(args);return;
        }
        if(args.length==1&&"--application-browser-worker".equals(args[0])) {
            com.jobassistant.service.assistance.ApplicationBrowserWorker.run();
            return;
        }
        SpringApplication.run(JobAssistantApplication.class, args);
    }
}
