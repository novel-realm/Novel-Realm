package com.novelrealm.module.account.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class WelcomeMailConfig {

    static final String EXECUTOR = "welcomeMailExecutor";

    /** The mails an hour may bring, {@code app.auth.throttle.welcome-mails}. */
    private static final int QUEUED_MAILS = 100;
    private static final int SHUTDOWN_SECONDS = 10;

    /** A thread of its own: a mail server that hangs holds neither a sign-up nor the scheduled jobs. */
    @Bean(name = EXECUTOR)
    ThreadPoolTaskExecutor welcomeMailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("welcome-mail-");
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(QUEUED_MAILS);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(SHUTDOWN_SECONDS);

        return executor;
    }
}
