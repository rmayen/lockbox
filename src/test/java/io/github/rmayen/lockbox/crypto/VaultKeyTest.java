package io.github.rmayen.lockbox.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class VaultKeyTest {

    /** From the tests of the Argon2 reference implementation (src/test.c, Argon2id, version 0x13). */
    @Test
    void matchesAPublishedArgon2idResult() {
        VaultKey key = VaultKey.derive("password".toCharArray(), new KdfSettings(65536, 2, 1),
                "somesalt".getBytes(StandardCharsets.US_ASCII));
        assertEquals("09316115d5cf24ed5a15a31a3ba326e5cf32edc24702987c02b6566f61913cf7",
                HexFormat.of().formatHex(key.bytes()));
    }

    @Test
    void closingWipesTheKeyAndStopsItsUse() {
        VaultKey key = VaultKey.create("password".toCharArray(), new KdfSettings(8192, 1, 1));
        byte[] live = key.bytes();
        key.close();
        assertArrayEquals(new byte[32], live);
        assertThrows(IllegalStateException.class, () -> VaultCipher.encrypt(key, new byte[1]));
    }

    @Test
    void composedAndDecomposedAccentsGiveTheSameKey() {
        KdfSettings cheap = new KdfSettings(8192, 1, 1);
        String composed = Normalizer.normalize("café passphrase", Normalizer.Form.NFC);
        String decomposed = Normalizer.normalize(composed, Normalizer.Form.NFD);
        assertNotEquals(composed, decomposed);
        byte[] salt = new byte[16];
        assertArrayEquals(VaultKey.derive(composed.toCharArray(), cheap, salt).bytes(),
                VaultKey.derive(decomposed.toCharArray(), cheap, salt).bytes());
    }

    @Test
    void newVaultsUseTheRecommendedSettings() {
        assertEquals(64 * 1024, KdfSettings.DEFAULT.memoryKib());
        assertEquals(3, KdfSettings.DEFAULT.iterations());
        assertEquals(4, KdfSettings.DEFAULT.parallelism());
    }
}
