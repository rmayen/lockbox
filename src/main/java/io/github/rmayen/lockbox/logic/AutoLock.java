package io.github.rmayen.lockbox.logic;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Decides when the vault has been idle too long. It uses the wall clock because the JVM's elapsed-time
 * counter can stop while the computer sleeps.
 */
public final class AutoLock {

    private final Clock clock;
    private final Duration timeout;
    private Instant lastActivity;

    public AutoLock(Clock clock, Duration timeout) {
        this.clock = clock;
        this.timeout = timeout;
        this.lastActivity = clock.instant();
    }

    public void activity() {
        lastActivity = clock.instant();
    }

    /** The absolute value means that setting the clock far back also locks the vault. */
    public boolean isDue() {
        return Duration.between(lastActivity, clock.instant()).abs().compareTo(timeout) >= 0;
    }
}
