package com.nhcwash.backend.configs;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;

/**
 * Surfaces exceptions thrown by {@code @Async void} methods (notably mail dispatch) at ERROR level.
 *
 * <p>Without a custom handler, Spring's default {@code SimpleAsyncUncaughtExceptionHandler} logs such
 * failures inconspicuously and nothing propagates to the caller — which is precisely how the mail
 * outage stayed invisible. This makes any uncaught async failure loud in the logs.</p>
 */
@Configuration
public class AsyncConfig implements AsyncConfigurer {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (Throwable ex, Method method, Object... params) -> log.error(
                "Uncaught exception in @Async method {}.{} (args={}): {}",
                method.getDeclaringClass().getSimpleName(), method.getName(),
                Arrays.toString(params), ex.getMessage(), ex);
    }
}
