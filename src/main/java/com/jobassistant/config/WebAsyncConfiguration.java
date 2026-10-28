package com.jobassistant.config;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.*;

/** Streaming responses must not create an unbounded thread per archive request. */
@Configuration
public class WebAsyncConfiguration implements WebMvcConfigurer {
    @Bean
    public ThreadPoolTaskExecutor webResponseExecutor(){
        var executor=new ThreadPoolTaskExecutor();executor.setCorePoolSize(2);executor.setMaxPoolSize(4);executor.setQueueCapacity(8);executor.setThreadNamePrefix("web-response-");return executor;
    }
    @Override public void configureAsyncSupport(AsyncSupportConfigurer configurer){configurer.setTaskExecutor(webResponseExecutor());configurer.setDefaultTimeout(120000);}
}
