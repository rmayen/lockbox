package io.github.rmayen.lockbox.vault;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.crypto.UnreadableVaultException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VaultSessionTest {

    private static final KdfSettings CHEAP = new KdfSettings(KdfSettings.MIN_MEMORY_KIB, 1, 1);
    private static final String PASSWORD = "correct horse battery";

    @TempDir
    Path folder;
    private Path path;
    private final Entry entry = new Entry(UUID.randomUUID(), "Mail", "sam", "needle-in-file", "", "");
    private final Vault oneEntry = Vault.empty().with(entry);

    @BeforeEach
    void choosePath() {
        path = folder.resolve("test.lockbox");
    }

    private VaultSession create() throws IOException {
        return VaultSession.create(path, PASSWORD.toCharArray(), CHEAP);
    }

    private VaultSession open() throws IOException {
        return VaultSession.open(path, PASSWORD.toCharArray());
    }

    private List<String> filesInFolder() throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void savesAndOpensAgain() throws Exception {
        try (VaultSession session = create()) {
            assertEquals(Vault.empty(), open().vault());
            session.save(oneEntry);
            session.save(oneEntry.with(Entry.blank()));
            session.save(oneEntry);
        }
        assertEquals(oneEntry, open().vault());
        assertEquals(List.of("test.lockbox"), filesInFolder());
    }

    @Test
    void theFileDoesNotContainTheEntriesInPlainText() throws Exception {
        create().save(oneEntry);
        assertFalse(Files.readString(path, StandardCharsets.ISO_8859_1).contains("needle-in-file"));
    }

    @Test
    void wrongPasswordDamageAndOtherFilesGiveTheSameMessage() throws Exception {
        create().save(oneEntry);
        String wrongPassword = assertThrows(UnreadableVaultException.class,
                () -> VaultSession.open(path, "something else".toCharArray())).getMessage();

        byte[] bytes = Files.readAllBytes(path);
        bytes[bytes.length - 1] ^= 1;
        Files.write(path, bytes);
        assertEquals(wrongPassword, assertThrows(UnreadableVaultException.class, this::open).getMessage());

        Files.writeString(path, "not a vault");
        assertEquals(wrongPassword, assertThrows(UnreadableVaultException.class, this::open).getMessage());
    }

    @Test
    void refusesAHugeFileAndAFolder() throws Exception {
        try (RandomAccessFile huge = new RandomAccessFile(path.toFile(), "rw")) {
            huge.setLength(VaultFiles.MAX_BYTES + 1L);
        }
        assertThrows(UnreadableVaultException.class, this::open);
        assertThrows(UnreadableVaultException.class, () -> VaultSession.open(folder, PASSWORD.toCharArray()));
    }

    @Test
    void openingAMissingFileSaysSo() {
        assertThrows(NoSuchFileException.class, this::open);
    }

    @Test
    void creatingNeverOverwritesAFile() throws Exception {
        Files.writeString(path, "precious");
        assertThrows(FileAlreadyExistsException.class, this::create);
        assertEquals("precious", Files.readString(path));
    }

    @Test
    void createsFilesOnlyTheOwnerCanRead() throws Exception {
        assumeTrue(Files.getFileStore(folder).supportsFileAttributeView("posix"));
        VaultSession session = create();
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(path)));
        session.save(oneEntry);
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(path)));
    }

    @Test
    void aFailedSaveKeepsTheOldVaultAndLeavesNoTemporaryFile() throws Exception {
        VaultSession session = create();
        session.save(oneEntry);
        byte[] before = Files.readAllBytes(path);
        Entry tooBig = new Entry(UUID.randomUUID(), "Big", "", "", "", "x".repeat(VaultFiles.MAX_BYTES));

        assertThrows(IOException.class, () -> session.save(oneEntry.with(tooBig)));

        assertArrayEquals(before, Files.readAllBytes(path));
        assertEquals(oneEntry, session.vault());
        assertEquals(List.of("test.lockbox"), filesInFolder());
        session.save(Vault.empty());
        assertEquals(Vault.empty(), open().vault());
    }

    @Test
    void aFailedMoveRemovesTheTemporaryFile() throws Exception {
        // A folder with something in it cannot be replaced, so the final step fails.
        Files.createDirectory(path);
        Files.createFile(path.resolve("inside"));
        assertThrows(IOException.class, () -> VaultFiles.replace(path, new byte[10]));
        assertEquals(List.of("test.lockbox"), filesInFolder());
        assertTrue(Files.exists(path.resolve("inside")));
    }

    @Test
    void noticesThatTheFileChangedAndKeepsTheOtherVersion() throws Exception {
        VaultSession mine = create();
        VaultSession other = open();
        other.save(oneEntry);

        Vault myVersion = Vault.empty().with(Entry.blank());
        assertThrows(VaultChangedException.class, () -> mine.save(myVersion));
        assertEquals(oneEntry, open().vault());
        assertEquals(Vault.empty(), mine.vault());

        mine.saveOverChangedFile(myVersion);
        assertEquals(myVersion, open().vault());
        mine.save(Vault.empty());
        assertThrows(VaultChangedException.class, () -> other.save(oneEntry));
    }

    @Test
    void noticesThatTheFileWasDeleted() throws Exception {
        VaultSession session = create();
        Files.delete(path);
        assertThrows(VaultMissingException.class, () -> session.save(oneEntry));
        assertFalse(Files.exists(path));
        session.restoreMissingFile(oneEntry);
        assertEquals(oneEntry, open().vault());
        session.save(Vault.empty());
        assertEquals(Vault.empty(), open().vault());
    }

    @Test
    void restoringDoesNotReplaceAFileThatCameBack() throws Exception {
        VaultSession session = create();
        Files.writeString(path, "came back");
        assertThrows(VaultChangedException.class, () -> session.restoreMissingFile(oneEntry));
        assertEquals("came back", Files.readString(path));
        assertEquals(Vault.empty(), session.vault());
    }

    @Test
    void savingThroughALinkKeepsTheLink() throws Exception {
        assumeTrue(Files.getFileStore(folder).supportsFileAttributeView("posix"));
        create().close();
        Path link = Files.createSymbolicLink(folder.resolve("link.lockbox"), path);
        VaultSession.open(link, PASSWORD.toCharArray()).save(oneEntry);
        assertTrue(Files.isSymbolicLink(link));
        assertEquals(oneEntry, open().vault());
    }

    @Test
    void aClosedSessionCannotSave() throws Exception {
        VaultSession session = create();
        byte[] before = Files.readAllBytes(path);
        session.close();
        assertThrows(IllegalStateException.class, () -> session.save(oneEntry));
        assertEquals(Vault.empty(), session.vault());
        assertArrayEquals(before, Files.readAllBytes(path));
    }

    @Test
    void savingPutsANewFileInPlaceInsteadOfWritingIntoTheOldOne() throws Exception {
        VaultSession session = create();
        byte[] before = Files.readAllBytes(path);
        // A second name for the same file keeps the old contents only if the file itself is not written to.
        Path oldFile = Files.createLink(folder.resolve("old"), path);
        session.save(oneEntry);
        assertArrayEquals(before, Files.readAllBytes(oldFile));
        assertEquals(oneEntry, open().vault());
    }

    @Test
    void noticesAChangeThatKeepsTheSameLength() throws Exception {
        VaultSession mine = create();
        mine.save(oneEntry);
        long length = Files.size(path);
        open().save(Vault.empty().with(new Entry(entry.id(), "Mail", "sam", "another-secret", "", "")));
        assertEquals(length, Files.size(path));
        assertThrows(VaultChangedException.class, () -> mine.save(Vault.empty()));
    }
}
