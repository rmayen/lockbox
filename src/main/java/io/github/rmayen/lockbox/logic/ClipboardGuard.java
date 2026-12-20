package io.github.rmayen.lockbox.logic;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Copies text and later clears it, unless something else has been copied since. */
public final class ClipboardGuard {

    private final TextClipboard clipboard;
    private final Clock clock;
    private final Duration delay;
    private String copied;
    private Instant copiedAt;

    public ClipboardGuard(TextClipboard clipboard, Clock clock, Duration delay) {
        this.clipboard = clipboard;
        this.clock = clock;
        this.delay = delay;
    }

    public void copy(String text) {
        clipboard.write(text);
        copied = text;
        copiedAt = clock.instant();
    }

    /** Clears the clipboard if the delay has passed. Returns whether it removed anything. */
    public boolean clearIfDue() {
        if (copied == null || Duration.between(copiedAt, clock.instant()).abs().compareTo(delay) < 0) {
            return false;
        }
        return clearNow();
    }

    /** Clears the clipboard if it still holds the copied text. Returns whether it did. */
    public boolean clearNow() {
        boolean stillThere = copied != null && copied.equals(clipboard.read());
        if (stillThere) {
            clipboard.clear();
        }
        copied = null;
        return stillThere;
    }
}
