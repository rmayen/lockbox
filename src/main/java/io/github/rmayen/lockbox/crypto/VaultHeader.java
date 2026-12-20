package io.github.rmayen.lockbox.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The unencrypted start of a vault file. Numbers are big-endian.
 *
 * <pre>
 * offset size
 *      0    7  "LOCKBOX"
 *      7    1  format version
 *      8    4  Argon2id memory in KiB
 *     12    4  Argon2id iterations
 *     16    4  Argon2id parallelism
 *     20   16  salt
 *     36   12  AES-GCM nonce
 *     48       ciphertext followed by the 16-byte tag
 * </pre>
 */
public record VaultHeader(KdfSettings kdf, byte[] salt, byte[] nonce) {

    static final byte[] MAGIC = "LOCKBOX".getBytes(StandardCharsets.US_ASCII);
    static final byte VERSION = 1;
    static final int SALT_BYTES = 16;
    static final int NONCE_BYTES = 12;
    static final int SIZE = MAGIC.length + 1 + 3 * Integer.BYTES + SALT_BYTES + NONCE_BYTES;

    byte[] toBytes() {
        return ByteBuffer.allocate(SIZE)
                .put(MAGIC)
                .put(VERSION)
                .putInt(kdf.memoryKib())
                .putInt(kdf.iterations())
                .putInt(kdf.parallelism())
                .put(salt)
                .put(nonce)
                .array();
    }

    /** Reads the header without trusting it: the KDF limits are checked before anything uses them. */
    public static VaultHeader parse(byte[] file) throws UnreadableVaultException {
        if (file.length < SIZE + VaultCipher.TAG_BYTES) {
            throw new UnreadableVaultException();
        }
        ByteBuffer in = ByteBuffer.wrap(file);
        byte[] magic = new byte[MAGIC.length];
        in.get(magic);
        if (!Arrays.equals(magic, MAGIC) || in.get() != VERSION) {
            throw new UnreadableVaultException();
        }
        try {
            KdfSettings kdf = new KdfSettings(in.getInt(), in.getInt(), in.getInt());
            byte[] salt = new byte[SALT_BYTES];
            byte[] nonce = new byte[NONCE_BYTES];
            in.get(salt).get(nonce);
            return new VaultHeader(kdf, salt, nonce);
        } catch (IllegalArgumentException e) {
            throw new UnreadableVaultException();
        }
    }
}
