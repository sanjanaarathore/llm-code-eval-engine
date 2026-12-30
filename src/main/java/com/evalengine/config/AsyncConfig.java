package com.evalengine.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/** Provides bounded virtual-thread execution capacity for asynchronous evaluations. */
@Configuration
public class AsyncConfig {

    @Bean(name = "evalTaskExecutor", destroyMethod = "close")
    public ExecutorService evalTaskExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    @Bean(name = "evalConcurrencySemaphore")
    public Semaphore evalConcurrencySemaphore(AppProperties properties) {
        int maxConcurrent = properties.sandbox() != null
                ? Math.max(1, properties.sandbox().maxConcurrency() * 2)
                : 8;
        return new Semaphore(maxConcurrent, true);
    }
}
