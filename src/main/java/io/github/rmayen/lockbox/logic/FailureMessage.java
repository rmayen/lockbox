package io.github.rmayen.lockbox.logic;

import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import io.github.rmayen.lockbox.vault.VaultChangedException;
import io.github.rmayen.lockbox.vault.VaultMissingException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;

/** Turns an exception into a sentence for the user. */
public final class FailureMessage {

    private FailureMessage() {
    }

    public static String of(Throwable failure) {
        return switch (failure) {
            case UnreadableVaultException e -> e.getMessage();
            case VaultChangedException e -> e.getMessage();
            case VaultMissingException e -> e.getMessage();
            case FileAlreadyExistsException e ->
                    "A file with that name already exists. Open it, or choose another name.";
            case NoSuchFileException e -> "That file or folder does not exist.";
            case AccessDeniedException e -> "The system did not allow access to that file or folder.";
            case AtomicMoveNotSupportedException e ->
                    "This folder does not support safe saving. Keep the vault somewhere else.";
            // The message of these exceptions is a bare path, so only the reason is of use.
            case FileSystemException e when e.getReason() != null ->
                    "The file could not be read or written: " + e.getReason() + ".";
            case IOException e ->
                    "The file could not be read or written. Check that the disk is connected and has free space.";
            default -> "Something went wrong (" + failure.getClass().getSimpleName() + ").";
        };
    }
}
