package io.github.rmayen.lockbox.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.rmayen.lockbox.FakeClipboard;
import io.github.rmayen.lockbox.TestClock;
import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.vault.Entry;
import io.github.rmayen.lockbox.vault.Vault;
import io.github.rmayen.lockbox.vault.VaultSession;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

/** Drives the real screens with a simulated mouse and keyboard. No window appears: see the pom. */
class MainWindowTest extends ApplicationTest {

    private static final String PASSWORD = "correct horse battery";
    private static final KdfSettings CHEAP = new KdfSettings(KdfSettings.MIN_MEMORY_KIB, 1, 1);

    @TempDir
    static Path folder;

    private final Path path = folder.resolve(UUID.randomUUID() + ".lockbox");
    private final TestClock clock = new TestClock();
    private final FakeClipboard clipboard = new FakeClipboard();
    private Stage stage;
    private MainWindow window;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        window = new MainWindow(stage, clipboard, clock, CHEAP, path);
        window.show();
        // The tests share one stage, and some of them make it smaller.
        stage.setWidth(960);
        stage.setHeight(640);
    }

    @AfterEach
    void closeWindow() {
        interact(() -> window.close());
    }

    // Helpers

    private void waitUntil(BooleanSupplier condition) {
        try {
            WaitForAsyncUtils.waitFor(20, TimeUnit.SECONDS,
                    () -> WaitForAsyncUtils.asyncFx(condition::getAsBoolean).get());
        } catch (TimeoutException e) {
            throw new AssertionError("The interface did not reach the expected state", e);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    private boolean visible(String id) {
        return lookup(id).tryQuery().filter(node -> {
            for (Node n = node; n != null; n = n.getParent()) {
                if (!n.isVisible()) {
                    return false;
                }
            }
            return true;
        }).isPresent();
    }

    private String text(String id) {
        Node node = lookup(id).query();
        return node instanceof TextInputControl input ? input.getText() : ((Labeled) node).getText();
    }

    private void focus(String id) {
        interact(() -> lookup(id).query().requestFocus());
    }

    private MainWindowTest type(String id, String value) {
        clickOn(id);
        // Typing letter by letter is slow. The keyboard tests use write() instead.
        interact(() -> ((TextInputControl) lookup(id).query()).setText(value));
        return this;
    }

    private int listSize() {
        return lookup("#entryList").queryAs(ListView.class).getItems().size();
    }

    private void waitForStatus(String status) {
        waitUntil(() -> visible("#statusLabel") && text("#statusLabel").equals(status));
    }

    private void createVault() {
        type("#passwordField", PASSWORD);
        type("#repeatField", PASSWORD);
        clickOn("#submitButton");
        waitUntil(() -> visible("#entryList"));
    }

    private void unlock() {
        type("#passwordField", PASSWORD);
        clickOn("#submitButton");
        waitUntil(() -> visible("#entryList"));
    }

    private void addEntry(String title, String username, String password) {
        clickOn("#newButton");
        type("#titleField", title);
        type("#usernameField", username);
        type("#hiddenPassword", password);
        clickOn("#saveButton");
        waitForStatus("Saved.");
    }

    /** Keeps the worker busy until the latch is opened, so that a save stays in progress. */
    private CountDownLatch holdWorker() {
        CountDownLatch release = new CountDownLatch(1);
        window.tasks.run(() -> release.await(30, TimeUnit.SECONDS), done -> { }, failure -> { });
        return release;
    }

    private void askToCloseWindow() {
        interact(() -> stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST)));
    }

    private void changeFileElsewhere() throws IOException {
        try (VaultSession other = VaultSession.open(path, PASSWORD.toCharArray())) {
            other.save(Vault.empty().with(new Entry(UUID.randomUUID(), "Theirs", "", "", "", "")));
        }
    }

    private void addEntryWithoutWaiting(String title) {
        clickOn("#newButton");
        type("#titleField", title);
        clickOn("#saveButton");
    }

    private Vault onDisk() throws IOException {
        try (VaultSession session = VaultSession.open(path, PASSWORD.toCharArray())) {
            return session.vault();
        }
    }

    // Tests

    @Test
    void createAddSearchEditDeleteLockAndReopen() throws Exception {
        createVault();
        addEntry("Mail", "sam@example.com", "first-password");
        addEntry("Bank", "sam", "second-password");
        assertEquals(2, listSize());
        assertEquals("Bank", text("#titleLabel"));

        type("#searchField", "mail");
        assertEquals(1, listSize());
        clickOn("sam@example.com");
        assertEquals("Mail", text("#titleLabel"));

        clickOn("#editButton");
        type("#titleField", "Work mail");
        clickOn("#saveButton");
        waitForStatus("Saved.");
        assertEquals("Work mail", text("#titleLabel"));

        clickOn("#deleteButton");
        clickOn("#promptCancel");
        assertEquals(1, listSize());
        clickOn("#deleteButton");
        clickOn("#promptYes");
        waitForStatus("Deleted.");
        assertEquals(0, listSize());

        clickOn("#lockButton");
        assertFalse(visible("#entryList"));
        assertEquals("Locked.", text("#message"));
        unlock();
        assertEquals(1, listSize());
        assertEquals("Bank", onDisk().entries().getFirst().title());
        assertEquals("second-password", onDisk().entries().getFirst().password());
    }

    @Test
    void aWrongPasswordShowsTheHonestMessageAndAllowsAnotherTry() {
        createVault();
        clickOn("#lockButton");
        type("#passwordField", "not the password");
        clickOn("#submitButton");
        waitUntil(() -> text("#message").startsWith("Could not open this vault."));
        assertTrue(text("#message").contains("wrong") && text("#message").contains("damaged"));
        assertEquals("", text("#passwordField"));
        unlock();
    }

    @Test
    void creatingChecksTheMasterPassword() {
        type("#passwordField", "short");
        clickOn("#submitButton");
        assertTrue(text("#message").contains("at least 12"));
        type("#passwordField", PASSWORD);
        type("#repeatField", PASSWORD + "x");
        clickOn("#submitButton");
        assertTrue(text("#message").contains("do not match"));
        assertFalse(Files.exists(path));
    }

    @Test
    void passwordsStayHiddenUntilShown() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        assertFalse(text("#passwordLabel").contains("first"));
        clickOn("#showPasswordButton");
        assertEquals("first-password", text("#passwordLabel"));

        clickOn("#editButton");
        assertTrue(visible("#hiddenPassword"));
        assertFalse(visible("#shownPassword"));
        clickOn("#showPassword");
        assertTrue(visible("#shownPassword"));
        clickOn("#cancelButton");

        addEntry("Bank", "sam", "second-password");
        clickOn("Mail");
        assertFalse(text("#passwordLabel").contains("first"));
    }

    @Test
    void copiedPasswordsAreClearedOnlyIfStillThere() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#copyPasswordButton");
        assertEquals("first-password", clipboard.read());
        clock.advance(Duration.ofSeconds(19));
        interact(window::tick);
        assertEquals("first-password", clipboard.read());
        clock.advance(Duration.ofSeconds(1));
        interact(window::tick);
        assertNull(clipboard.read());
        assertEquals("Clipboard cleared.", text("#statusLabel"));

        clickOn("#copyPasswordButton");
        clipboard.write("shopping list");
        clock.advance(Duration.ofSeconds(20));
        interact(window::tick);
        assertEquals("shopping list", clipboard.read());
    }

    @Test
    void locksWhenIdleEvenWithAFormOpen() {
        createVault();
        clickOn("#newButton");
        type("#titleField", "Unfinished");
        clock.advance(Duration.ofMinutes(5).minusSeconds(1));
        interact(window::tick);
        assertTrue(visible("#titleField"));
        clock.advance(Duration.ofSeconds(1));
        interact(window::tick);
        assertTrue(visible("#passwordField"));
        assertTrue(text("#message").contains("without activity"));
        assertTrue(lookup("#titleField").tryQuery().isEmpty());
    }

    @Test
    void theFirstKeyAfterALongSleepLocksInsteadOfCountingAsActivity() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clock.advance(Duration.ofHours(8));
        interact(() -> stage.getScene().getRoot().fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.A, false, false, false, false)));
        assertTrue(visible("#passwordField"));
    }

    @Test
    void aChangedFileIsNotOverwrittenWithoutAsking() throws Exception {
        createVault();
        Entry theirs = new Entry(UUID.randomUUID(), "Theirs", "", "", "", "");
        try (VaultSession other = VaultSession.open(path, PASSWORD.toCharArray())) {
            other.save(Vault.empty().with(theirs));
        }

        clickOn("#newButton");
        type("#titleField", "Mine");
        clickOn("#saveButton");
        waitUntil(() -> visible("#promptBar"));
        assertEquals(theirs, onDisk().entries().getFirst());

        clickOn("#promptCancel");
        assertEquals("Mine", text("#titleField"));

        clickOn("#saveButton");
        waitUntil(() -> visible("#promptBar"));
        clickOn("#promptYes");
        waitForStatus("Saved.");
        assertEquals("Mine", onDisk().entries().getFirst().title());
    }

    @Test
    void aChangedFileCanBeKept() throws Exception {
        createVault();
        try (VaultSession other = VaultSession.open(path, PASSWORD.toCharArray())) {
            other.save(Vault.empty().with(new Entry(UUID.randomUUID(), "Theirs", "", "", "", "")));
        }
        clickOn("#newButton");
        type("#titleField", "Mine");
        clickOn("#saveButton");
        waitUntil(() -> visible("#promptBar"));
        clickOn("#promptOther");
        unlock();
        assertEquals("Theirs", onDisk().entries().getFirst().title());
        assertEquals(1, listSize());
    }

    @Test
    void lockingAsksBeforeDiscardingUnsavedText() {
        createVault();
        clickOn("#newButton");
        type("#titleField", "Unfinished");
        clickOn("#lockButton");
        assertTrue(visible("#promptBar"));
        clickOn("#promptCancel");
        assertEquals("Unfinished", text("#titleField"));
        clickOn("#lockButton");
        clickOn("#promptYes");
        assertTrue(visible("#passwordField"));
    }

    @Test
    void theGeneratorFillsInThePassword() {
        createVault();
        clickOn("#newButton");
        type("#titleField", "Mail");
        clickOn("#showGenerator");
        clickOn("#symbols");
        clickOn("#generateButton");
        assertTrue(text("#shownPassword").matches("[A-Za-z0-9]{20}"), "20 letters and digits");
        assertTrue(visible("#shownPassword"));
        clickOn("#saveButton");
        waitForStatus("Saved.");
    }

    @Test
    void everythingWorksFromTheKeyboard() {
        write(PASSWORD).push(KeyCode.TAB).write(PASSWORD).push(KeyCode.ENTER);
        waitUntil(() -> visible("#entryList"));
        push(KeyCode.SHORTCUT, KeyCode.N);
        write("Mail").push(KeyCode.TAB).write("sam").push(KeyCode.TAB).write("first-password");
        push(KeyCode.SHORTCUT, KeyCode.S);
        waitForStatus("Saved.");
        push(KeyCode.SHORTCUT, KeyCode.F);
        write("mai").push(KeyCode.DOWN);
        assertEquals("Mail", text("#titleLabel"));
        push(KeyCode.SHORTCUT, KeyCode.SHIFT, KeyCode.C);
        assertEquals("first-password", clipboard.read());
        push(KeyCode.SHORTCUT, KeyCode.E);
        write("x").push(KeyCode.ESCAPE);
        assertTrue(visible("#promptBar"));
        push(KeyCode.ESCAPE);
        assertFalse(visible("#promptBar"));
        assertTrue(visible("#titleField"));
        push(KeyCode.SHORTCUT, KeyCode.L);
        assertTrue(visible("#promptBar"));
    }

    @Test
    void buttonsKeepTheirFullTextInTheSmallestWindow() {
        createVault();
        addEntry("A title that goes on and on and on and on and on and on and on", "sam", "first-password");
        interact(() -> {
            stage.setWidth(stage.getMinWidth());
            stage.setHeight(stage.getMinHeight());
        });
        for (String id : new String[] {"#lockButton", "#newButton", "#editButton", "#deleteButton",
            "#showPasswordButton", "#copyPasswordButton"}) {
            Labeled button = lookup(id).queryAs(Labeled.class);
            assertTrue(button.getWidth() >= Math.floor(button.prefWidth(-1)), id + " is cut off");
            double right = button.localToScene(button.getBoundsInLocal()).getMaxX();
            assertTrue(right <= stage.getScene().getWidth(), id + " is outside the window");
        }
    }

    @Test
    void enterPressesTheFocusedButtonAndSavesOnlyFromTextFields() throws Exception {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#editButton");
        type("#titleField", "Changed");
        focus("#cancelButton");
        push(KeyCode.ENTER);
        assertEquals("Discard your changes?", text("#promptLabel"));
        focus("#promptYes");
        push(KeyCode.ENTER);
        assertFalse(visible("#titleField"));
        assertEquals("Mail", onDisk().entries().getFirst().title());

        clickOn("#editButton");
        focus("#showGenerator");
        push(KeyCode.ENTER);
        assertTrue(visible("#generateButton"));
        type("#websiteField", "mail.example.com").push(KeyCode.ENTER);
        waitForStatus("Saved.");

        focus("#deleteButton");
        push(KeyCode.ENTER);
        focus("#promptYes");
        push(KeyCode.ENTER);
        waitForStatus("Deleted.");
        assertEquals(0, onDisk().entries().size());
    }

    @Test
    void theSearchBoxHasFocusAfterUnlocking() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        addEntry("Bank", "sam", "second-password");
        clickOn("#lockButton");
        unlock();
        write("mail");
        assertEquals("mail", text("#searchField"));
        push(KeyCode.DOWN);
        assertEquals("Mail", text("#titleLabel"));
    }

    @Test
    void aMissingFileIsReportedAndCanBeWrittenAgain() throws Exception {
        createVault();
        addEntry("Mail", "sam", "first-password");
        Files.delete(path);
        addEntryWithoutWaiting("Bank");
        waitUntil(() -> visible("#promptBar"));
        assertTrue(text("#promptLabel").contains("moved or deleted"));
        assertFalse(visible("#promptOther"), "locking would lose the last copy");

        clickOn("#promptCancel");
        clickOn("#lockButton");
        assertTrue(text("#promptLabel").contains("missing"));
        clickOn("#promptCancel");

        clickOn("#saveButton");
        waitUntil(() -> visible("#promptBar"));
        clickOn("#promptYes");
        waitForStatus("Saved.");
        assertEquals(2, onDisk().entries().size());
        clickOn("#lockButton");
        assertTrue(visible("#passwordField"));
    }

    @Test
    void closingDuringASaveWaitsForItAndThenCloses() throws Exception {
        createVault();
        CountDownLatch release = holdWorker();
        addEntryWithoutWaiting("Mail");
        askToCloseWindow();
        assertFalse(visible("#promptBar"));
        assertTrue(lookup("#titleField").query().isDisabled());
        assertTrue(stage.isShowing());
        release.countDown();
        waitUntil(() -> !stage.isShowing());
        assertEquals("Mail", onDisk().entries().getFirst().title());
    }

    @Test
    void lockingDuringASaveThatFailsKeepsTheFormAndTheShortcuts() throws Exception {
        createVault();
        changeFileElsewhere();
        CountDownLatch release = holdWorker();
        addEntryWithoutWaiting("Mine");
        push(KeyCode.SHORTCUT, KeyCode.L);
        assertFalse(visible("#promptBar"));
        release.countDown();
        waitUntil(() -> visible("#promptBar"));
        assertTrue(text("#promptLabel").contains("changed on disk"));
        push(KeyCode.ESCAPE);
        assertFalse(visible("#promptBar"));
        assertEquals("Mine", text("#titleField"));
        clickOn("#titleField");
        push(KeyCode.ESCAPE);
        assertEquals("Discard your changes?", text("#promptLabel"));
    }

    @Test
    void theLockShortcutWorksWhileAQuestionIsOpen() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#editButton");
        type("#titleField", "Changed").push(KeyCode.ESCAPE);
        push(KeyCode.SHORTCUT, KeyCode.L);
        assertEquals("You have unsaved changes.", text("#promptLabel"));
        clickOn("#promptYes");
        assertTrue(visible("#passwordField"));

        unlock();
        clickOn("Mail");
        clickOn("#deleteButton");
        push(KeyCode.SHORTCUT, KeyCode.L);
        assertTrue(visible("#passwordField"));
        unlock();
        assertEquals(1, listSize());
    }

    @Test
    void aSaveThatFailsAfterLockingIsReportedAfterUnlocking() throws Exception {
        createVault();
        changeFileElsewhere();
        CountDownLatch release = holdWorker();
        addEntryWithoutWaiting("Mine");
        clock.advance(Duration.ofMinutes(5));
        interact(window::tick);
        type("#passwordField", PASSWORD);
        clickOn("#submitButton");
        release.countDown();
        waitUntil(() -> visible("#entryList"));
        assertTrue(text("#statusLabel").startsWith("Your last change was not saved."));
    }

    @Test
    void lockingClearsACopiedPasswordButNothingElse() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#copyPasswordButton");
        clickOn("#lockButton");
        assertNull(clipboard.read());

        unlock();
        clickOn("Mail");
        clickOn("#copyPasswordButton");
        clipboard.write("shopping list");
        clickOn("#lockButton");
        assertEquals("shopping list", clipboard.read());
    }

    @Test
    void theTimerLocksByItselfAndStopsOnExit() {
        createVault();
        clock.advance(Duration.ofMinutes(5));
        waitUntil(() -> visible("#passwordField"));
        interact(window::close);
        waitUntil(() -> Thread.getAllStackTraces().keySet().stream()
                .noneMatch(thread -> thread.getName().startsWith("lockbox-")));
    }

    @Test
    void aBrokenCharacterIsRefusedInsteadOfSavedAsAQuestionMark() throws Exception {
        createVault();
        clickOn("#newButton");
        type("#titleField", "Mail");
        interact(() -> lookup("#notesArea").queryTextInputControl().setText("half " + (char) 0xD83D));
        clickOn("#saveButton");
        assertTrue(text("#problem").contains("broken character"));
        assertEquals(0, onDisk().entries().size());
    }

    @Test
    void tabReachesAndLeavesTheNotesAndKeepsThemInView() {
        createVault();
        interact(() -> {
            stage.setWidth(stage.getMinWidth());
            stage.setHeight(stage.getMinHeight());
        });
        clickOn("#newButton");
        clickOn("#showGenerator");
        focus("#websiteField");
        push(KeyCode.TAB);
        Node notes = lookup("#notesArea").query();
        assertTrue(notes.isFocused());
        focus("#titleField");
        interact(() -> lookup("#scroll").queryAs(ScrollPane.class).setVvalue(0));
        focus("#notesArea");
        Bounds shown = notes.localToScene(notes.getBoundsInLocal());
        Node scroll = lookup("#scroll").query();
        Bounds area = scroll.localToScene(scroll.getBoundsInLocal());
        assertTrue(shown.getMinY() >= area.getMinY() && shown.getMaxY() <= area.getMaxY(), shown + " in " + area);

        write("note").push(KeyCode.TAB);
        assertEquals("note", text("#notesArea"));
        assertTrue(lookup("#cancelButton").query().isFocused());
        focus("#notesArea");
        push(KeyCode.SHIFT, KeyCode.TAB);
        assertTrue(lookup("#websiteField").query().isFocused());
    }

    @Test
    void usingTheMouseOrKeyboardPutsOffTheLock() {
        createVault();
        clock.advance(Duration.ofMinutes(4));
        moveTo("#entryList");
        clock.advance(Duration.ofMinutes(4));
        interact(window::tick);
        assertTrue(visible("#entryList"));
        push(KeyCode.A);
        clock.advance(Duration.ofMinutes(4));
        interact(window::tick);
        assertTrue(visible("#entryList"));
    }

    @Test
    void copyUsernameCopiesTheUsername() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#copyUsernameButton");
        assertEquals("sam", clipboard.read());
    }

    @Test
    void exitClearsACopiedPassword() {
        createVault();
        addEntry("Mail", "sam", "first-password");
        clickOn("#copyPasswordButton");
        interact(window::close);
        assertNull(clipboard.read());
    }

    @Test
    void lockingWipesTheKey() throws Exception {
        VaultSession session = VaultSession.create(path, PASSWORD.toCharArray(), CHEAP);
        session.save(Vault.empty().with(Entry.blank()));
        interact(() -> window.openVault(session));
        clickOn("#lockButton");
        interact(window::close);
        assertThrows(IllegalStateException.class, () -> session.save(Vault.empty()));
        assertEquals(Vault.empty(), session.vault());
    }

    @Test
    void closingTheWindowAsksAboutUnsavedText() {
        createVault();
        clickOn("#newButton");
        type("#titleField", "Unfinished");
        askToCloseWindow();
        assertEquals("You have unsaved changes.", text("#promptLabel"));
        assertTrue(stage.isShowing());
        clickOn("#promptCancel");
        assertEquals("Unfinished", text("#titleField"));
        askToCloseWindow();
        clickOn("#promptYes");
        assertFalse(stage.isShowing());
    }

    @Test
    void aFailedSaveKeepsTheFormAndTheOldList() throws Exception {
        createVault();
        // A folder with something in it cannot be replaced by the new file.
        Files.delete(path);
        Files.createDirectories(path.resolve("inside"));
        addEntryWithoutWaiting("Mail");
        waitUntil(() -> visible("#promptBar"));
        clickOn("#promptYes");
        waitUntil(() -> text("#statusLabel").startsWith("Not saved. "));
        assertEquals("Mail", text("#titleField"));
        clickOn("#cancelButton");
        clickOn("#promptYes");
        type("#searchField", "mail");
        assertEquals(0, listSize());
    }
}
