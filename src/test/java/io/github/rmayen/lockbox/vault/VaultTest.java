package io.github.rmayen.lockbox.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VaultTest {

    private static Entry entry(String title, String username, String password, String website, String notes) {
        return new Entry(UUID.randomUUID(), title, username, password, website, notes);
    }

    private final Entry mail = entry("Mail", "sam@example.com", "secret-one", "mail.example.com", "");
    private final Entry bank = entry("bank", "sam", "secret-two", "bank.example", "Branch on Main Street");
    private final Vault vault = Vault.empty().with(mail).with(bank);

    @Test
    void anEmptySearchReturnsEverythingSortedByTitle() {
        assertEquals(List.of(bank, mail), vault.search(""));
        assertEquals(List.of(bank, mail), vault.search("   "));
    }

    @Test
    void searchIgnoresCaseAndLooksInEveryFieldButThePassword() {
        assertEquals(List.of(mail), vault.search("MAIL"));
        assertEquals(List.of(mail), vault.search("sam@"));
        assertEquals(List.of(bank), vault.search("bank.example"));
        assertEquals(List.of(bank), vault.search("main street"));
        assertEquals(List.of(), vault.search("secret"));
    }

    @Test
    void searchNeedsEveryWordInAnyOrder() {
        assertEquals(List.of(bank), vault.search("street sam"));
        assertEquals(List.of(), vault.search("street nobody"));
    }

    @Test
    void savingAnEntryWithTheSameIdReplacesIt() {
        Entry renamed = new Entry(mail.id(), "Work mail", "", "", "", "");
        Vault next = vault.with(renamed);
        assertEquals(List.of(bank, renamed), next.search(""));
        assertEquals(List.of(bank, mail), vault.search(""), "the old vault must not change");
    }

    @Test
    void removesAnEntry() {
        assertEquals(List.of(bank), vault.without(mail.id()).entries());
    }

    @Test
    void printingAnEntryDoesNotRevealIt() {
        assertFalse(vault.toString().contains("secret"));
        assertFalse(vault.toString().contains("sam"));
    }
}
