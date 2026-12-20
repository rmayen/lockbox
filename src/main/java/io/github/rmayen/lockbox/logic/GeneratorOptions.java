package io.github.rmayen.lockbox.logic;

/** What a generated password may contain. */
public record GeneratorOptions(int length, boolean lowercase, boolean uppercase, boolean digits, boolean symbols) {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;
    public static final GeneratorOptions DEFAULT = new GeneratorOptions(20, true, true, true, true);

    public GeneratorOptions {
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new IllegalArgumentException("Password length is outside the allowed range");
        }
        if (!lowercase && !uppercase && !digits && !symbols) {
            throw new IllegalArgumentException("Choose at least one kind of character");
        }
    }
}
