package io.github.rmayen.lockbox.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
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
}
