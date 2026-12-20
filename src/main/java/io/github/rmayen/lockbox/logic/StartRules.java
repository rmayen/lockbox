package io.github.rmayen.lockbox.logic;

import java.util.Optional;

/** Checks the start form before any slow work begins. */
public final class StartRules {

    public static final int MIN_PASSWORD_LENGTH = 12;

    private StartRules() {
    }

    /** What is wrong with the form, or empty if it can be submitted. */
    public static Optional<String> problem(boolean creating, String path, String password, String repeated) {
        if (path.isBlank()) {
            return Optional.of("Choose a vault file.");
        }
        if (password.isEmpty()) {
            return Optional.of("Enter the master password.");
        }
        if (!TextRules.canBeStored(password)) {
            return Optional.of("The master password contains a broken character. Type it again.");
        }
        if (creating && password.length() < MIN_PASSWORD_LENGTH) {
            return Optional.of("Use at least " + MIN_PASSWORD_LENGTH + " characters for the master password.");
        }
        if (creating && !password.equals(repeated)) {
            return Optional.of("The two passwords do not match.");
        }
        return Optional.empty();
    }
}
