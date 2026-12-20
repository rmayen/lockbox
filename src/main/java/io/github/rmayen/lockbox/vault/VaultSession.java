package io.github.rmayen.lockbox.vault;

import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.crypto.VaultCipher;
import io.github.rmayen.lockbox.crypto.VaultHeader;
import io.github.rmayen.lockbox.crypto.VaultKey;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * An unlocked vault file. It keeps the key, not the master password. The methods are synchronized so
 * that locking cannot wipe the key halfway through a save.
 */
public final class VaultSession implements AutoCloseable {

    private final Path path;
    private final VaultKey key;
    private Vault vault;
    private byte[] lastKnownFile;

    private VaultSession(Path path, VaultKey key, Vault vault, byte[] lastKnownFile) {
        this.path = path;
        this.key = key;
        this.vault = vault;
        this.lastKnownFile = lastKnownFile;
    }

    /** Creates an empty vault. Fails if the file already exists. */
    public static VaultSession create(Path path, char[] password, KdfSettings kdf) throws IOException {
        VaultKey key = VaultKey.create(password, kdf);
        try {
            byte[] file = encrypt(key, Vault.empty());
            VaultFiles.create(path, file);
            return new VaultSession(path.toRealPath(), key, Vault.empty(), file);
        } catch (IOException | RuntimeException e) {
            key.close();
            throw e;
        }
    }

    public static VaultSession open(Path path, char[] password) throws IOException {
        // Follow links now, so that a later save replaces the real file and not the link to it.
        Path realPath = path.toRealPath();
        byte[] file = VaultFiles.read(realPath);
        VaultHeader header = VaultHeader.parse(file);
        VaultKey key = VaultKey.derive(password, header.kdf(), header.salt());
        try {
            byte[] plaintext = VaultCipher.decrypt(key, file);
            try {
                return new VaultSession(realPath, key, VaultCodec.decode(plaintext), file);
            } finally {
                Arrays.fill(plaintext, (byte) 0);
            }
        } catch (IOException | RuntimeException e) {
            key.close();
            throw e;
        }
    }

    public Path path() {
        return path;
    }

    public synchronized Vault vault() {
        return vault;
    }

    /**
     * Saves the given contents. If this throws, the session still holds the last saved contents.
     *
     * @throws VaultChangedException if something else changed the file since it was last read or written
     * @throws VaultMissingException if the file was moved or deleted
     */
    public synchronized void save(Vault next) throws IOException {
        try {
            if (!VaultFiles.hasBytes(path, lastKnownFile)) {
                throw new VaultChangedException();
            }
        } catch (NoSuchFileException e) {
            throw new VaultMissingException();
        }
        replaceFile(next);
    }

    /** Writes the file again after it went missing. If one has appeared there since, it is left alone. */
    public synchronized void restoreMissingFile(Vault next) throws IOException {
        byte[] file = encrypt(key, next);
        try {
            VaultFiles.create(path, file);
        } catch (FileAlreadyExistsException e) {
            throw new VaultChangedException();
        }
        vault = next;
        lastKnownFile = file;
    }

    /** Saves even if the file changed on disk. Only for when the user has chosen to. */
    public synchronized void saveOverChangedFile(Vault next) throws IOException {
        replaceFile(next);
    }

    private void replaceFile(Vault next) throws IOException {
        byte[] file = encrypt(key, next);
        VaultFiles.replace(path, file);
        vault = next;
        lastKnownFile = file;
    }

    private static byte[] encrypt(VaultKey key, Vault vault) {
        byte[] plaintext = VaultCodec.encode(vault);
        try {
            return VaultCipher.encrypt(key, plaintext);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    /** Wipes the key and lets go of the entries. */
    @Override
    public synchronized void close() {
        key.close();
        vault = Vault.empty();
    }
}
