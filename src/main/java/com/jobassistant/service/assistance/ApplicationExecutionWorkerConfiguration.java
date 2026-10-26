package com.jobassistant.service.assistance;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/** No HTTP server, authentication endpoints, job ingestion or model providers in the execution role. */
@Configuration @Profile("application-worker")
@EnableAutoConfiguration(exclude={org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration.class,org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration.class,org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration.class})
@EntityScan("com.jobassistant.entity") @EnableJpaRepositories("com.jobassistant.repository") @EnableScheduling
@Import({ApplicationPreparationService.class,ApplicationAdapterRegistry.class,ApplicationAssistanceProperties.class,ApplicationBrowserWorkerClient.class,ApplicationTaskScheduler.class,ApplicationTaskScheduler.Scheduling.class,com.jobassistant.service.ApplicationService.class,com.jobassistant.service.CurrentUserService.class,com.jobassistant.service.ResumePdfService.class})
public class ApplicationExecutionWorkerConfiguration {
    public ApplicationExecutionWorkerConfiguration(ApplicationAssistanceProperties properties){properties.setExecuteTasks(true);properties.setChromiumSandbox(true);}
}
