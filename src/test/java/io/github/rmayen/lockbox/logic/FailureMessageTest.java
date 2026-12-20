package io.github.rmayen.lockbox.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.rmayen.lockbox.vault.VaultChangedException;
import io.github.rmayen.lockbox.vault.VaultMissingException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.util.List;
import org.junit.jupiter.api.Test;

class FailureMessageTest {

    private static final String PATH = "/some/folder/vault.lockbox";

    @Test
    void neverShowsARawPathOrNull() {
        for (Exception failure : List.of(new NoSuchFileException(PATH), new AccessDeniedException(PATH),
                new FileAlreadyExistsException(PATH), new AtomicMoveNotSupportedException(PATH, PATH, null),
                new FileSystemException(PATH), new IOException(PATH), new IOException(),
                new VaultChangedException(), new VaultMissingException(), new IllegalStateException(PATH))) {
            String message = FailureMessage.of(failure);
            assertFalse(message.contains("/some") || message.contains("null"), message);
        }
    }

    @Test
    void keepsAReasonGivenByTheSystem() {
        assertEquals("The file could not be read or written: Read-only file system.",
                FailureMessage.of(new FileSystemException(PATH, null, "Read-only file system")));
    }
}
