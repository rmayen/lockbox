package io.github.rmayen.lockbox.vault;

import java.io.IOException;

/** The vault file is gone from where it was opened. Nothing was saved. */
public final class VaultMissingException extends IOException {

    public VaultMissingException() {
        super("The vault file was moved or deleted since it was opened.");
    }
}
