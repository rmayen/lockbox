package io.github.rmayen.lockbox.logic;

import java.nio.charset.StandardCharsets;

/** Checks that text can be stored exactly as typed. */
public final class TextRules {

    private TextRules() {
    }

    /** False for text with half of a surrogate pair, which UTF-8 would turn into a question mark. */
    public static boolean canBeStored(String text) {
        return StandardCharsets.UTF_8.newEncoder().canEncode(text);
    }
}
