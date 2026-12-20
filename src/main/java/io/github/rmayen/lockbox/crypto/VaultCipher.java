package io.github.rmayen.lockbox.crypto;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Turns vault contents into the bytes of a vault file and back, using the JDK's AES-256-GCM. */
public final class VaultCipher {

    static final int TAG_BYTES = 16;

    private static final SecureRandom RANDOM = new SecureRandom();

    private VaultCipher() {
    }

    public static byte[] encrypt(VaultKey key, byte[] plaintext) {
        // The key stays the same between saves, so the nonce must not: GCM breaks if a pair repeats.
        byte[] nonce = new byte[VaultHeader.NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        byte[] header = new VaultHeader(key.kdf(), key.salt(), nonce).toBytes();
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce);
            cipher.updateAAD(header);
            byte[] file = Arrays.copyOf(header, header.length + cipher.getOutputSize(plaintext.length));
            cipher.doFinal(plaintext, 0, plaintext.length, file, header.length);
            return file;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM encryption failed", e);
        }
    }

    public static byte[] decrypt(VaultKey key, byte[] file) throws UnreadableVaultException {
        byte[] nonce = VaultHeader.parse(file).nonce();
        try {
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, nonce);
            cipher.updateAAD(file, 0, VaultHeader.SIZE);
            return cipher.doFinal(file, VaultHeader.SIZE, file.length - VaultHeader.SIZE);
        } catch (AEADBadTagException e) {
            throw new UnreadableVaultException();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM decryption failed", e);
        }
    }

    private static Cipher cipher(int mode, VaultKey key, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key.bytes(), "AES"),
                new GCMParameterSpec(TAG_BYTES * 8, nonce));
        return cipher;
    }
}
