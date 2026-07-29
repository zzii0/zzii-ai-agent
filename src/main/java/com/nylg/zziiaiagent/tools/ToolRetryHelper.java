package com.nylg.zziiaiagent.tools;

import com.github.rholder.retry.Retryer;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * 工具层统一重试封装，避免各 Tool 复制 RetryerBuilder 样板代码。
 */
public final class ToolRetryHelper {

    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    private ToolRetryHelper() {
    }

    public static <T> T callWithIoRetry(Callable<T> callable, int maxAttempts, long initialWaitMs) throws Exception {
        Retryer<T> retryer = RetryerBuilder.<T>newBuilder()
                .withStopStrategy(StopStrategies.stopAfterAttempt(maxAttempts))
                .withWaitStrategy(WaitStrategies.exponentialWait(initialWaitMs, TimeUnit.MILLISECONDS))
                .retryIfExceptionOfType(IOException.class)
                .build();
        return retryer.call(callable);
    }

    public static <T> T callWithExceptionRetry(Callable<T> callable, int maxAttempts, long initialWaitMs) throws Exception {
        return callWithExceptionRetry(callable, maxAttempts, initialWaitMs, null);
    }

    public static <T> T callWithExceptionRetry(Callable<T> callable,
                                               int maxAttempts,
                                               long initialWaitMs,
                                               Predicate<T> retryIfResult) throws Exception {
        RetryerBuilder<T> builder = RetryerBuilder.<T>newBuilder()
                .withStopStrategy(StopStrategies.stopAfterAttempt(maxAttempts))
                .withWaitStrategy(WaitStrategies.exponentialWait(initialWaitMs, TimeUnit.MILLISECONDS))
                .retryIfException();
        if (retryIfResult != null) {
            // 使用显式泛型 lambda，避免 Retryer 泛型退化为 Object
            builder.retryIfResult((T input) -> retryIfResult.test(input));
        }
        Retryer<T> retryer = builder.build();
        return retryer.call(callable);
    }

    public static String lastCauseMessage(Throwable e) {
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        return cause.getMessage() != null ? cause.getMessage() : e.toString();
    }
}
