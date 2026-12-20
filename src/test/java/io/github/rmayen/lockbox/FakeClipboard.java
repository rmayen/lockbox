package io.github.rmayen.lockbox;

import io.github.rmayen.lockbox.logic.TextClipboard;

/** Stands in for the system clipboard, so tests never touch the real one. */
public final class FakeClipboard implements TextClipboard {

    private volatile String text;

    @Override
    public String read() {
        return text;
    }

    @Override
    public void write(String text) {
        this.text = text;
    }

    @Override
    public void clear() {
        text = null;
    }
}
