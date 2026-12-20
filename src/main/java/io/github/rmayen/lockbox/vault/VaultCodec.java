package io.github.rmayen.lockbox.vault;

import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Turns entries into the bytes that get encrypted: a count, then for each entry its id and five
 * strings. Each string is its UTF-8 length followed by its bytes.
 */
final class VaultCodec {

    private VaultCodec() {
    }

    static byte[] encode(Vault vault) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(vault.entries().size());
            for (Entry entry : vault.entries()) {
                out.writeLong(entry.id().getMostSignificantBits());
                out.writeLong(entry.id().getLeastSignificantBits());
                writeText(out, entry.title());
                writeText(out, entry.username());
                writeText(out, entry.password());
                writeText(out, entry.website());
                writeText(out, entry.notes());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static Vault decode(byte[] plaintext) throws UnreadableVaultException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(plaintext))) {
            int count = in.readInt();
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                UUID id = new UUID(in.readLong(), in.readLong());
                entries.add(new Entry(id, readText(in), readText(in), readText(in), readText(in), readText(in)));
            }
            if (count < 0 || in.available() > 0) {
                throw new UnreadableVaultException();
            }
            return new Vault(entries);
        } catch (IOException e) {
            throw new UnreadableVaultException();
        }
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(utf8.length);
        out.write(utf8);
    }

    private static String readText(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > in.available()) {
            throw new UnreadableVaultException();
        }
        return new String(in.readNBytes(length), StandardCharsets.UTF_8);
    }
}
