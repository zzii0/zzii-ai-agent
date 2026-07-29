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
        return buildIoRetryer(maxAttempts, initialWaitMs).call(callable);
    }

    public static <T> T callWithExceptionRetry(Callable<T> callable, int maxAttempts, long initialWaitMs) throws Exception {
        return buildExceptionRetryer(maxAttempts, initialWaitMs, null).call(callable);
    }

    public static <T> T callWithExceptionRetry(Callable<T> callable,
                                               int maxAttempts,
                                               long initialWaitMs,
                                               Predicate<T> retryIfResult) throws Exception {
        return buildExceptionRetryer(maxAttempts, initialWaitMs, retryIfResult).call(callable);
    }

    private static <T> Retryer<T> buildIoRetryer(int maxAttempts, long initialWaitMs) {
        return RetryerBuilder.<T>newBuilder()
                .withStopStrategy(StopStrategies.stopAfterAttempt(maxAttempts))
                .withWaitStrategy(WaitStrategies.exponentialWait(initialWaitMs, TimeUnit.MILLISECONDS))
                .retryIfExceptionOfType(IOException.class)
                .build();
    }

    private static <T> Retryer<T> buildExceptionRetryer(int maxAttempts,
                                                        long initialWaitMs,
                                                        Predicate<T> retryIfResult) {
        RetryerBuilder<T> builder = RetryerBuilder.<T>newBuilder()
                .withStopStrategy(StopStrategies.stopAfterAttempt(maxAttempts))
                .withWaitStrategy(WaitStrategies.exponentialWait(initialWaitMs, TimeUnit.MILLISECONDS))
                .retryIfException();
        if (retryIfResult != null) {
            builder.retryIfResult(retryIfResult::test);
        }
        return builder.build();
    }

    public static String lastCauseMessage(Throwable e) {
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        return cause.getMessage() != null ? cause.getMessage() : e.toString();
    }
}
