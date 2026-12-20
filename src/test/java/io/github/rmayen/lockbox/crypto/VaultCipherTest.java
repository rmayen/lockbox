package io.github.rmayen.lockbox.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class VaultCipherTest {

    private static final KdfSettings CHEAP = new KdfSettings(KdfSettings.MIN_MEMORY_KIB, 1, 1);
    private static final char[] PASSWORD = "correct horse battery".toCharArray();
    private static final byte[] PLAINTEXT = "some vault contents".getBytes(StandardCharsets.UTF_8);

    /** Opens a file the way the app does: everything but the password comes from the file. */
    private static byte[] open(char[] password, byte[] file) throws UnreadableVaultException {
        VaultHeader header = VaultHeader.parse(file);
        return VaultCipher.decrypt(VaultKey.derive(password, header.kdf(), header.salt()), file);
    }

    private static byte[] newFile() {
        return VaultCipher.encrypt(VaultKey.create(PASSWORD, CHEAP), PLAINTEXT);
    }

    @Test
    void decryptsWhatItEncrypted() throws Exception {
        assertArrayEquals(PLAINTEXT, open(PASSWORD, newFile()));
    }

    @Test
    void rejectsAWrongPassword() {
        byte[] file = newFile();
        assertThrows(UnreadableVaultException.class, () -> open("correct horse batterz".toCharArray(), file));
    }

    @Test
    void rejectsAChangeToAnyByte() {
        VaultKey key = VaultKey.create(PASSWORD, CHEAP);
        byte[] file = VaultCipher.encrypt(key, PLAINTEXT);
        for (int i = 0; i < file.length; i++) {
            byte[] changed = file.clone();
            changed[i] ^= 1;
            // The right key is given, so this shows that the whole header is authenticated too.
            assertThrows(UnreadableVaultException.class, () -> VaultCipher.decrypt(key, changed), "byte " + i);
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"magic,0", "version,7", "memory,11", "iterations,15", "parallelism,19", "salt,20", "nonce,36",
        "ciphertext,48"})
    void rejectsAChangedFieldWhenOpenedFromTheFile(String field, int offset) {
        byte[] file = newFile();
        file[offset] ^= 2;
        assertThrows(UnreadableVaultException.class, () -> open(PASSWORD, file));
    }

    @Test
    void rejectsAFileCutShortAtAnyLength() {
        VaultKey key = VaultKey.create(PASSWORD, CHEAP);
        byte[] file = VaultCipher.encrypt(key, PLAINTEXT);
        for (int length = 0; length < file.length; length++) {
            byte[] cut = Arrays.copyOf(file, length);
            assertThrows(UnreadableVaultException.class, () -> VaultCipher.decrypt(key, cut), "length " + length);
        }
    }

    @Test
    void rejectsExtraBytes() {
        byte[] file = newFile();
        assertThrows(UnreadableVaultException.class, () -> open(PASSWORD, Arrays.copyOf(file, file.length + 1)));
    }

    @ParameterizedTest
    @CsvSource({
        "2147483647, 1, 1", "-1, 1, 1", "0, 1, 1", "8191, 1, 1", "262145, 1, 1",
        "8192, 2147483647, 1", "8192, 0, 1", "8192, 11, 1", "8192, -1, 1",
        "8192, 1, 2147483647", "8192, 1, 0", "8192, 1, 9", "8192, 1, -1"})
    void refusesExtremeKdfSettingsBeforeUsingThem(int memory, int iterations, int parallelism) {
        byte[] file = newFile();
        ByteBuffer.wrap(file).putInt(8, memory).putInt(12, iterations).putInt(16, parallelism);
        assertThrows(UnreadableVaultException.class, () -> VaultHeader.parse(file));
        assertThrows(IllegalArgumentException.class, () -> new KdfSettings(memory, iterations, parallelism));
    }

    @Test
    void twoSavesOfTheSameContentsDiffer() {
        VaultKey key = VaultKey.create(PASSWORD, CHEAP);
        byte[] first = VaultCipher.encrypt(key, PLAINTEXT);
        byte[] second = VaultCipher.encrypt(key, PLAINTEXT);
        assertFalse(Arrays.equals(first, 36, 48, second, 36, 48), "nonce");
        assertFalse(Arrays.equals(first, 48, first.length, second, 48, second.length), "ciphertext");
    }

    @Test
    void twoVaultsWithTheSamePasswordHaveDifferentSaltsAndKeys() {
        VaultKey first = VaultKey.create(PASSWORD, CHEAP);
        VaultKey second = VaultKey.create(PASSWORD, CHEAP);
        assertFalse(Arrays.equals(first.salt(), second.salt()));
        assertFalse(Arrays.equals(first.bytes(), second.bytes()));
    }

    @Test
    void headerStoresTheDocumentedLayout() throws Exception {
        byte[] file = VaultCipher.encrypt(VaultKey.create(PASSWORD, new KdfSettings(9000, 2, 3)), PLAINTEXT);
        ByteBuffer in = ByteBuffer.wrap(file);
        assertEquals("LOCKBOX", new String(file, 0, 7, StandardCharsets.US_ASCII));
        assertEquals(1, file[7]);
        assertEquals(9000, in.getInt(8));
        assertEquals(2, in.getInt(12));
        assertEquals(3, in.getInt(16));
        assertEquals(48 + PLAINTEXT.length + 16, file.length);
        assertArrayEquals(PLAINTEXT, open(PASSWORD, file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pässwörd with ünïcode", "密码密码密码密码密码密码"})
    void acceptsPasswordsOutsideAscii(String password) throws Exception {
        byte[] file = VaultCipher.encrypt(VaultKey.create(password.toCharArray(), CHEAP), PLAINTEXT);
        assertArrayEquals(PLAINTEXT, open(password.toCharArray(), file));
    }
}
