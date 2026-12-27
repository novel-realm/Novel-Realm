package com.novelrealm.module.notification.social;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class PublicationConfig {

    static final String EXECUTOR = "publicationExecutor";

    /** One task per publication, in commit order on this instance, independent of FCM latency. */
    @Bean(name = EXECUTOR)
    ThreadPoolTaskExecutor publicationExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("publication-");
        executor.setMaxPoolSize(1);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);

        return executor;
    }
}
