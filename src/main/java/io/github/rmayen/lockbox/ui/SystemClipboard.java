package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.logic.TextClipboard;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/** The real clipboard. JavaFX only allows its use on the JavaFX thread. */
final class SystemClipboard implements TextClipboard {

    @Override
    public String read() {
        return Clipboard.getSystemClipboard().getString();
    }

    @Override
    public void write(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    @Override
    public void clear() {
        Clipboard.getSystemClipboard().clear();
    }
}
