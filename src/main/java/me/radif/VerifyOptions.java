package me.radif;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

/**
 * Options for {@link RadifClient#verifyMessage(byte[], String, String, VerifyOptions)}: how far
 * the message's time may be from the clock, and the clock itself (for tests).
 */
public final class VerifyOptions {

    /** The tolerance when none is given: five minutes. */
    public static final Duration DEFAULT_TOLERANCE = Duration.ofSeconds(300);

    private final Duration tolerance;
    private final Clock clock;

    private VerifyOptions(Duration tolerance, Clock clock) {
        this.tolerance = tolerance;
        this.clock = clock;
    }

    /** Five minutes of tolerance against the system clock. */
    public static VerifyOptions defaults() {
        return new VerifyOptions(DEFAULT_TOLERANCE, Clock.systemUTC());
    }

    /** These options with another tolerance. */
    public VerifyOptions withTolerance(Duration tolerance) {
        Objects.requireNonNull(tolerance, "tolerance");
        if (tolerance.isNegative()) {
            throw new IllegalArgumentException("tolerance must not be negative");
        }
        return new VerifyOptions(tolerance, clock);
    }

    /** These options with another clock. */
    public VerifyOptions withClock(Clock clock) {
        return new VerifyOptions(tolerance, Objects.requireNonNull(clock, "clock"));
    }

    /** How far the message's time may be from the clock, either way. */
    public Duration getTolerance() {
        return tolerance;
    }

    /** The clock the message's time is compared with. */
    public Clock getClock() {
        return clock;
    }
}
