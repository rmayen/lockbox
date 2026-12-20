package io.github.rmayen.lockbox.vault;

import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;

/** Reads and writes vault files. It only sees encrypted bytes. */
final class VaultFiles {

    static final int MAX_BYTES = 16 * 1024 * 1024;

    private VaultFiles() {
    }

    static byte[] read(Path path) throws IOException {
        if (Files.exists(path) && !Files.isRegularFile(path)) {
            throw new UnreadableVaultException();
        }
        try (InputStream in = Files.newInputStream(path)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new UnreadableVaultException();
            }
            return bytes;
        }
    }

    /** Writes a new file and fails if the name is taken. */
    static void create(Path path, byte[] bytes) throws IOException {
        // Creating an empty file first claims the name in one step, so nothing can be overwritten.
        Files.createFile(path, ownerOnly(path));
        try {
            replace(path, bytes);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(path);
            throw e;
        }
    }

    /**
     * Replaces the file in one step. The old file stays whole until the new bytes are on the disk, so
     * a crash or a full disk leaves either the old vault or the new one, never half of one.
     */
    static void replace(Path path, byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) {
            throw new FileSystemException(path.toString(), null, "the vault would be too large");
        }
        Path folder = path.toAbsolutePath().getParent();
        Path temporary = Files.createTempFile(folder, ".lockbox-", ".tmp", ownerOnly(path));
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
        forceFolder(folder);
    }

    /** Makes the rename itself survive a power cut. Windows cannot open a folder, so it is skipped there. */
    private static void forceFolder(Path folder) {
        try (FileChannel channel = FileChannel.open(folder, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException e) {
            // The new file is already in place, so reporting a failed save here would be wrong.
        }
    }

    private static FileAttribute<?>[] ownerOnly(Path path) {
        if (!path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            return new FileAttribute<?>[0];
        }
        return new FileAttribute<?>[] {
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
        };
    }

    /** Whether the file still holds exactly these bytes. A missing file does not. */
    static boolean hasBytes(Path path, byte[] expected) throws IOException {
        try {
            return Arrays.equals(read(path), expected);
        } catch (NoSuchFileException | UnreadableVaultException e) {
            return false;
        }
    }
}
