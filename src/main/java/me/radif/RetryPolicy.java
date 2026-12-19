package me.radif;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * How long to wait before each retry: 0.5 s before the first, then 1 s, doubling before each next
 * one up to 8 s, plus up to 25% random jitter.
 */
final class RetryPolicy {

    /** Waits for a duration; replaced in tests so retries do not sleep. */
    interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    static final Sleeper THREAD_SLEEPER = duration -> Thread.sleep(duration.toMillis());

    private static final long FIRST_DELAY_MILLIS = 500;
    private static final double MAX_JITTER_FRACTION = 0.25;
    private static final int MAX_DOUBLINGS = 4;

    private RetryPolicy() {
    }

    /**
     * @param retryNumber 1 for the first retry, 2 for the second, and so on
     */
    static Duration delayBeforeRetry(int retryNumber) {
        long baseMillis = FIRST_DELAY_MILLIS << Math.min(retryNumber - 1, MAX_DOUBLINGS);
        long jitterMillis = (long) (baseMillis * MAX_JITTER_FRACTION * ThreadLocalRandom.current().nextDouble());
        return Duration.ofMillis(baseMillis + jitterMillis);
    }
}
