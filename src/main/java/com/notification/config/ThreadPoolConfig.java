package com.notification.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.*;

@Configuration
public class ThreadPoolConfig {

    @Value("${notification.worker.pool-size:4}")
    private int poolSize;

    @Bean
    public Executor deliveryExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
            poolSize, poolSize,
            0L, TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<>(),
            new ThreadFactory() {
                private int count = 0;
                @Override
                public Thread newThread(Runnable r) {
                    return new Thread(r, "delivery-worker-" + count++);
                }
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
        );
        return executor;
    }
}
