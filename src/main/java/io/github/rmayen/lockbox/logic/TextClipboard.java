package io.github.rmayen.lockbox.logic;

/** The parts of the system clipboard the app uses, so that tests can replace it. */
public interface TextClipboard {

    /** The text on the clipboard, or null if it holds none. */
    String read();

    void write(String text);

    void clear();
}
