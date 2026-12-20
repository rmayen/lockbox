package io.github.rmayen.lockbox.vault;

import java.util.UUID;

/** One saved login. */
public record Entry(UUID id, String title, String username, String password, String website, String notes) {

    public static Entry blank() {
        return new Entry(UUID.randomUUID(), "", "", "", "", "");
    }

    /** Records print every field by default, which would put passwords in logs and stack traces. */
    @Override
    public String toString() {
        return "Entry[" + id + "]";
    }
}
