package io.github.rmayen.lockbox.logic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.rmayen.lockbox.TestClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class AutoLockTest {

    private final TestClock clock = new TestClock();
    private final AutoLock autoLock = new AutoLock(clock, Duration.ofMinutes(5));

    @Test
    void isDueOnceTheTimeoutHasPassed() {
        clock.advance(Duration.ofMinutes(5).minusMillis(1));
        assertFalse(autoLock.isDue());
        clock.advance(Duration.ofMillis(1));
        assertTrue(autoLock.isDue());
    }

    @Test
    void activityStartsTheWaitAgain() {
        clock.advance(Duration.ofMinutes(4));
        autoLock.activity();
        clock.advance(Duration.ofMinutes(4));
        assertFalse(autoLock.isDue());
        clock.advance(Duration.ofMinutes(1));
        assertTrue(autoLock.isDue());
    }

    @Test
    void settingTheClockFarBackLocksInsteadOfWaitingLonger() {
        clock.advance(Duration.ofSeconds(-1));
        assertFalse(autoLock.isDue());
        clock.advance(Duration.ofHours(-1));
        assertTrue(autoLock.isDue());
    }
}
