package io.github.rmayen.lockbox.vault;

import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Turns entries into the bytes that get encrypted: a count, then for each entry its id and five
 * strings. Each string is its UTF-8 length followed by its bytes.
 */
final class VaultCodec {

    private static final int TEXTS_PER_ENTRY = 5;

    private VaultCodec() {
    }

    static byte[] encode(Vault vault) {
        List<byte[]> texts = new ArrayList<>();
        try {
            long size = Integer.BYTES;
            for (Entry entry : vault.entries()) {
                size += 2 * Long.BYTES;
                for (String text : List.of(entry.title(), entry.username(), entry.password(), entry.website(),
                        entry.notes())) {
                    byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
                    texts.add(utf8);
                    size += Integer.BYTES + utf8.length;
                }
            }
            // The exact size is known first, because a growing buffer would leave old copies behind.
            ByteBuffer out = ByteBuffer.allocate(Math.toIntExact(size));
            out.putInt(vault.entries().size());
            Iterator<byte[]> next = texts.iterator();
            for (Entry entry : vault.entries()) {
                out.putLong(entry.id().getMostSignificantBits());
                out.putLong(entry.id().getLeastSignificantBits());
                for (int i = 0; i < TEXTS_PER_ENTRY; i++) {
                    byte[] utf8 = next.next();
                    out.putInt(utf8.length).put(utf8);
                }
            }
            return out.array();
        } finally {
            texts.forEach(utf8 -> Arrays.fill(utf8, (byte) 0));
        }
    }

    static Vault decode(byte[] plaintext) throws UnreadableVaultException {
        ByteBuffer in = ByteBuffer.wrap(plaintext);
        try {
            int count = in.getInt();
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                UUID id = new UUID(in.getLong(), in.getLong());
                entries.add(new Entry(id, readText(in), readText(in), readText(in), readText(in), readText(in)));
            }
            if (count < 0 || in.hasRemaining()) {
                throw new UnreadableVaultException();
            }
            return new Vault(entries);
        } catch (BufferUnderflowException e) {
            throw new UnreadableVaultException();
        }
    }

    /** Reads straight from the plaintext array, so there is no second array to wipe. */
    private static String readText(ByteBuffer in) throws UnreadableVaultException {
        int length = in.getInt();
        if (length < 0 || length > in.remaining()) {
            throw new UnreadableVaultException();
        }
        String text = new String(in.array(), in.position(), length, StandardCharsets.UTF_8);
        in.position(in.position() + length);
        return text;
    }
}
