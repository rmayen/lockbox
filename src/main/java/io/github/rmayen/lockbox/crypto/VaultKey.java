package io.github.rmayen.lockbox.crypto;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

/** The AES key made from the master password, with the salt and settings needed to make it again. */
public final class VaultKey implements AutoCloseable {

    private static final int KEY_BYTES = 32;

    private final KdfSettings kdf;
    private final byte[] salt;
    private final byte[] key;
    private boolean closed;

    private VaultKey(KdfSettings kdf, byte[] salt, byte[] key) {
        this.kdf = kdf;
        this.salt = salt;
        this.key = key;
    }

    /** Makes a key for a new vault, with a random salt. */
    public static VaultKey create(char[] password, KdfSettings kdf) {
        byte[] salt = new byte[VaultHeader.SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return derive(password, kdf, salt);
    }

    /** Makes the key again from the salt and settings stored in a vault file. */
    public static VaultKey derive(char[] password, KdfSettings kdf, byte[] salt) {
        CharSequence text = CharBuffer.wrap(password);
        // An accented letter can be one character or two. NFC makes both spellings give the same key.
        // The check avoids an extra copy of the password in the usual case.
        if (!Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
            text = Normalizer.normalize(text, Normalizer.Form.NFC);
        }
        ByteBuffer encoded = StandardCharsets.UTF_8.encode(CharBuffer.wrap(text));
        byte[] passwordBytes = new byte[encoded.remaining()];
        encoded.get(passwordBytes);
        Arrays.fill(encoded.array(), (byte) 0);
        try {
            Argon2BytesGenerator argon2 = new Argon2BytesGenerator();
            argon2.init(new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                    .withMemoryAsKB(kdf.memoryKib())
                    .withIterations(kdf.iterations())
                    .withParallelism(kdf.parallelism())
                    .withSalt(salt)
                    .build());
            byte[] key = new byte[KEY_BYTES];
            argon2.generateBytes(passwordBytes, key);
            return new VaultKey(kdf, salt.clone(), key);
        } finally {
            Arrays.fill(passwordBytes, (byte) 0);
        }
    }

    KdfSettings kdf() {
        return kdf;
    }

    byte[] salt() {
        return salt.clone();
    }

    /** The live key bytes, not a copy, so that closing wipes the only array this class made. */
    byte[] bytes() {
        if (closed) {
            throw new IllegalStateException("The vault is locked");
        }
        return key;
    }

    @Override
    public void close() {
        closed = true;
        Arrays.fill(key, (byte) 0);
    }
}
