package io.github.rmayen.lockbox.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VaultCodecTest {

    private final Vault vault = Vault.empty()
            .with(new Entry(UUID.randomUUID(), "Café", "sam", "p\tss \"quoted\"", "", "two\nlines 🔑"))
            .with(new Entry(UUID.randomUUID(), "", "", "", "", ""));

    @Test
    void roundTrips() throws Exception {
        assertEquals(vault, VaultCodec.decode(VaultCodec.encode(vault)));
        assertEquals(Vault.empty(), VaultCodec.decode(VaultCodec.encode(Vault.empty())));
    }

    @Test
    void rejectsContentsThatDoNotParse() {
        byte[] bytes = VaultCodec.encode(vault);
        assertThrows(UnreadableVaultException.class, () -> VaultCodec.decode(Arrays.copyOf(bytes, bytes.length - 1)));
        assertThrows(UnreadableVaultException.class, () -> VaultCodec.decode(Arrays.copyOf(bytes, bytes.length + 1)));
        assertThrows(UnreadableVaultException.class,
                () -> VaultCodec.decode(ByteBuffer.allocate(4).putInt(Integer.MAX_VALUE).array()));
        assertThrows(UnreadableVaultException.class,
                () -> VaultCodec.decode(ByteBuffer.allocate(4).putInt(-1).array()));
    }
}
