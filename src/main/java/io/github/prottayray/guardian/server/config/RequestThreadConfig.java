package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.filter.OverloadFilter;
import org.springframework.boot.tomcat.TomcatProtocolHandlerCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
public class RequestThreadConfig {

    /*
     * Tomcat has 200. They would share 10 connections to PostgreSQL and often one processor, so that every request
     * takes longer than its client waits. With fewer, the others wait where OverloadFilter sees how long.
     */
    private static final int THREADS = 50;

    // Not a bean, because Spring would also use it for work in the background.
    @Bean
    TomcatProtocolHandlerCustomizer<?> requestThreads(OverloadFilter overloadFilter) {
        return handler -> {
            ThreadPoolTaskExecutor threads = new ThreadPoolTaskExecutor();
            threads.setThreadNamePrefix("request-");
            threads.setCorePoolSize(THREADS);
            threads.setMaxPoolSize(THREADS);
            // Tomcat does not stop threads that it did not create. So they end by themselves.
            threads.setAllowCoreThreadTimeOut(true);
            threads.setDaemon(true);
            threads.setTaskDecorator(overloadFilter::timed);
            threads.initialize();
            handler.setExecutor(threads.getThreadPoolExecutor());
        };
    }
}
