package io.github.rmayen.lockbox.crypto;

import java.io.IOException;

/**
 * The file could not be opened. AES-GCM reports only that authentication failed, which happens for a
 * wrong password and for a changed file alike, so there is one message for every cause.
 */
public final class UnreadableVaultException extends IOException {

    public UnreadableVaultException() {
        super("Could not open this vault. The master password is wrong, or the file is damaged "
                + "or is not a vault this version can read.");
    }
}
