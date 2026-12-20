package io.github.rmayen.lockbox.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.rmayen.lockbox.FakeClipboard;
import io.github.rmayen.lockbox.TestClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ClipboardGuardTest {

    private final TestClock clock = new TestClock();
    private final FakeClipboard clipboard = new FakeClipboard();
    private final ClipboardGuard guard = new ClipboardGuard(clipboard, clock, Duration.ofSeconds(20));

    @Test
    void clearsTheCopiedTextAfterTheDelay() {
        guard.copy("secret");
        clock.advance(Duration.ofSeconds(19));
        assertFalse(guard.clearIfDue());
        assertEquals("secret", clipboard.read());
        clock.advance(Duration.ofSeconds(1));
        assertTrue(guard.clearIfDue());
        assertNull(clipboard.read());
    }

    @Test
    void leavesTextThatWasCopiedLaterByTheUser() {
        guard.copy("secret");
        clipboard.write("shopping list");
        clock.advance(Duration.ofSeconds(20));
        assertFalse(guard.clearIfDue());
        assertEquals("shopping list", clipboard.read());
    }

    @Test
    void copyingAgainRestartsTheDelay() {
        guard.copy("first");
        clock.advance(Duration.ofSeconds(15));
        guard.copy("second");
        clock.advance(Duration.ofSeconds(15));
        assertFalse(guard.clearIfDue());
        clock.advance(Duration.ofSeconds(5));
        assertTrue(guard.clearIfDue());
    }

    @Test
    void clearsAtOnceWhenTheAppCloses() {
        guard.copy("secret");
        assertTrue(guard.clearNow());
        assertNull(clipboard.read());
        clipboard.write("secret");
        assertFalse(guard.clearNow(), "it was already cleared once, so this text is the user's");
    }
}
