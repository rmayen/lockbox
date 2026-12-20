package io.github.rmayen.lockbox.vault;

import java.io.IOException;

/** The vault file is not the one this session last read or wrote. Nothing was saved. */
public final class VaultChangedException extends IOException {

    public VaultChangedException() {
        super("The vault file changed on disk since it was opened.");
    }
}
