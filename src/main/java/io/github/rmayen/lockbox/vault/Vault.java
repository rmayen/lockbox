package io.github.rmayen.lockbox.vault;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** The entries in a vault. It never changes: each edit makes a new one, kept only if it is saved. */
public record Vault(List<Entry> entries) {

    private static final Comparator<Entry> BY_TITLE =
            Comparator.comparing(Entry::title, String.CASE_INSENSITIVE_ORDER);

    public Vault {
        entries = List.copyOf(entries);
    }

    public static Vault empty() {
        return new Vault(List.of());
    }

    /** Adds the entry, or replaces the one with the same id. */
    public Vault with(Entry entry) {
        List<Entry> next = new ArrayList<>(without(entry.id()).entries);
        next.add(entry);
        return new Vault(next);
    }

    public Vault without(UUID id) {
        return new Vault(entries.stream().filter(entry -> !entry.id().equals(id)).toList());
    }

    /** Entries containing every word of the query, sorted by title. Passwords are not searched. */
    public List<Entry> search(String query) {
        String[] words = comparable(query).strip().split("\\s+");
        return entries.stream()
                .filter(entry -> matches(entry, words))
                .sorted(BY_TITLE)
                .toList();
    }

    private static boolean matches(Entry entry, String[] words) {
        String text = comparable(String.join("\n",
                entry.title(), entry.username(), entry.website(), entry.notes()));
        for (String word : words) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    /** Ignores case and whether an accented letter is stored as one character or two. */
    private static String comparable(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }
}
