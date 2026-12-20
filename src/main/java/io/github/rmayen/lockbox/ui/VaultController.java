package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.logic.ClipboardGuard;
import io.github.rmayen.lockbox.logic.FailureMessage;
import io.github.rmayen.lockbox.vault.Entry;
import io.github.rmayen.lockbox.vault.Vault;
import io.github.rmayen.lockbox.vault.VaultChangedException;
import io.github.rmayen.lockbox.vault.VaultMissingException;
import io.github.rmayen.lockbox.vault.VaultSession;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;

/** The main screen: the searchable list, the selected entry, and the form. */
public final class VaultController {

    private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

    // The same number of dots for every password, so the length is not given away.
    private static final String DOTS = "•".repeat(12);

    // Shortcut is Cmd on a Mac and Ctrl elsewhere.
    private static final KeyCombination FIND = KeyCombination.valueOf("Shortcut+F");
    private static final KeyCombination NEW = KeyCombination.valueOf("Shortcut+N");
    private static final KeyCombination EDIT = KeyCombination.valueOf("Shortcut+E");
    private static final KeyCombination SAVE = KeyCombination.valueOf("Shortcut+S");
    private static final KeyCombination LOCK = KeyCombination.valueOf("Shortcut+L");
    private static final KeyCombination COPY_PASSWORD = KeyCombination.valueOf("Shortcut+Shift+C");

    @FXML private Parent root;
    @FXML private Node content;
    @FXML private Node sidebar;
    @FXML private Label fileLabel;
    @FXML private TextField searchField;
    @FXML private ListView<Entry> entryList;
    @FXML private Label listPlaceholder;
    @FXML private Node emptyPane;
    @FXML private Node detailPane;
    @FXML private Label titleLabel;
    @FXML private Label usernameLabel;
    @FXML private Label passwordLabel;
    @FXML private Label websiteLabel;
    @FXML private Label notesLabel;
    @FXML private Button copyUsernameButton;
    @FXML private Button copyPasswordButton;
    @FXML private Button showPasswordButton;
    @FXML private Parent entryForm;
    @FXML private EntryFormController entryFormController;
    @FXML private HBox promptBar;
    @FXML private Label promptLabel;
    @FXML private Button promptYes;
    @FXML private Button promptOther;
    @FXML private Button promptCancel;
    @FXML private Label statusLabel;

    private MainWindow window;
    private VaultSession session;
    private BackgroundTasks tasks;
    private ClipboardGuard clipboard;
    private Vault vault = Vault.empty();
    private boolean passwordShown;
    private boolean saving;
    private boolean fileMissing;
    private Runnable closeAfterSave;
    private Node focusBefore;
    private boolean closed;

    void init(MainWindow window, VaultSession session, BackgroundTasks tasks, ClipboardGuard clipboard) {
        this.window = window;
        this.session = session;
        this.tasks = tasks;
        this.clipboard = clipboard;
        this.vault = session.vault();

        fileLabel.setText(session.path().getFileName().toString());
        entryList.setCellFactory(list -> new EntryCell());
        entryList.getSelectionModel().selectedItemProperty().addListener((property, old, entry) -> showDetails());
        searchField.textProperty().addListener((property, old, query) -> refreshList(selectedId()));
        entryFormController.init(this::saveEntry, this::cancelEdit);
        root.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);

        refreshList(null);
        // The split pane adds its contents when styles are applied. Until then the box cannot take focus.
        root.applyCss();
        searchField.requestFocus();
    }

    private void onKey(KeyEvent event) {
        if (handleKey(event)) {
            event.consume();
        }
    }

    /** Returns whether the key was a shortcut that applies right now. */
    private boolean handleKey(KeyEvent event) {
        boolean escape = event.getCode() == KeyCode.ESCAPE;
        if (LOCK.match(event)) {
            return press(this::lock);
        }
        if (promptBar.isVisible()) {
            return escape && press(promptCancel::fire);
        }
        if (content.isDisabled()) {
            return false;
        }
        if (entryForm.isVisible()) {
            return (SAVE.match(event) && press(entryFormController::save))
                    || (escape && press(this::cancelEdit));
        }
        if (FIND.match(event)) {
            return press(searchField::requestFocus);
        }
        if (NEW.match(event)) {
            return press(this::newEntry);
        }
        if (event.getCode() == KeyCode.DOWN && searchField.isFocused()) {
            return press(() -> {
                entryList.requestFocus();
                entryList.getSelectionModel().selectFirst();
            });
        }
        if (selected() == null) {
            return false;
        }
        return (EDIT.match(event) && press(this::editEntry))
                || (COPY_PASSWORD.match(event) && press(this::copyPassword));
    }

    private static boolean press(Runnable action) {
        action.run();
        return true;
    }

    // List and details

    private void refreshList(UUID select) {
        List<Entry> found = vault.search(searchField.getText());
        entryList.getItems().setAll(found);
        entryList.getSelectionModel().clearSelection();
        for (Entry entry : found) {
            if (entry.id().equals(select)) {
                entryList.getSelectionModel().select(entry);
                entryList.scrollTo(entry);
            }
        }
        listPlaceholder.setText(vault.entries().isEmpty() ? "No entries yet" : "No matches");
        showDetails();
    }

    private Entry selected() {
        return entryList.getSelectionModel().getSelectedItem();
    }

    private UUID selectedId() {
        return selected() == null ? null : selected().id();
    }

    private void showDetails() {
        Entry selected = selected();
        emptyPane.setVisible(selected == null);
        detailPane.setVisible(selected != null);
        Entry entry = selected == null ? Entry.blank() : selected;
        titleLabel.setText(entry.title());
        usernameLabel.setText(orDash(entry.username()));
        websiteLabel.setText(orDash(entry.website()));
        notesLabel.setText(orDash(entry.notes()));
        copyUsernameButton.setDisable(entry.username().isEmpty());
        copyPasswordButton.setDisable(entry.password().isEmpty());
        showPasswordButton.setDisable(entry.password().isEmpty());
        showPassword(entry.password(), false);
    }

    private void showPassword(String password, boolean shown) {
        passwordShown = shown;
        passwordLabel.setText(shown || password.isEmpty() ? orDash(password) : DOTS);
        showPasswordButton.setText(shown ? "Hide" : "Show");
    }

    private static String orDash(String text) {
        return text.isEmpty() ? "–" : text;
    }

    @FXML
    private void togglePassword() {
        showPassword(selected().password(), !passwordShown);
    }

    @FXML
    private void copyUsername() {
        copy("Username", selected().username());
    }

    @FXML
    private void copyPassword() {
        copy("Password", selected().password());
    }

    private void copy(String what, String value) {
        if (value.isEmpty()) {
            return;
        }
        clipboard.copy(value);
        showStatus(what + " copied. The clipboard clears in "
                + MainWindow.CLEAR_CLIPBOARD_AFTER.toSeconds() + " seconds.");
    }

    // Changes

    @FXML
    private void newEntry() {
        openForm(Entry.blank(), true);
    }

    @FXML
    private void editEntry() {
        openForm(selected(), false);
    }

    private void openForm(Entry entry, boolean isNew) {
        showStatus("");
        entryForm.setVisible(true);
        sidebar.setDisable(true);
        entryFormController.edit(entry, isNew);
    }

    private void closeForm() {
        entryForm.setVisible(false);
        sidebar.setDisable(false);
        entryFormController.clear();
        entryList.requestFocus();
    }

    private void cancelEdit() {
        if (entryFormController.hasChanges()) {
            ask("Discard your changes?", "Discard", this::closeForm);
        } else {
            closeForm();
        }
    }

    private void saveEntry(Entry entry) {
        commit(vault.with(entry), entry.id(), "Saved.", session::save);
    }

    @FXML
    private void deleteEntry() {
        Entry entry = selected();
        ask("Delete “" + entry.title() + "”? This cannot be undone.", "Delete",
                () -> commit(vault.without(entry.id()), null, "Deleted.", session::save));
    }

    /** One of the ways the session can write its contents to disk. */
    private interface Save {
        void write(Vault next) throws IOException;
    }

    /** Writes the new contents first and shows them only once they are safely on disk. */
    private void commit(Vault next, UUID select, String done, Save save) {
        saving = true;
        updateContent();
        tasks.run(() -> {
            save.write(next);
            return next;
        }, saved -> {
            if (!closed) {
                saving = false;
                updateContent();
                fileMissing = false;
                showSaved(saved, select, done);
                resumeClosing();
            }
        }, failure -> {
            if (closed) {
                window.reportLateFailure("Your last change was not saved. " + FailureMessage.of(failure));
                return;
            }
            saving = false;
            updateContent();
            if (failure instanceof VaultChangedException) {
                closeAfterSave = null;
                showStatus("Not saved.");
                ask("The vault file changed on disk since you opened it.",
                        "Replace it with my version", () -> commit(next, select, done, session::saveOverChangedFile));
                offerOther("Lock and keep the file",
                        () -> window.lock("Locked. Open the vault again to see the file on disk."));
            } else if (failure instanceof VaultMissingException) {
                closeAfterSave = null;
                fileMissing = true;
                showStatus("Not saved.");
                ask("The vault file was moved or deleted. The entries now exist only in this window.",
                        "Write the file again", () -> commit(next, select, done, session::restoreMissingFile));
            } else {
                showError("Not saved. " + FailureMessage.of(failure));
                resumeClosing();
            }
        });
    }

    /** Continues a lock or close that was asked for during the save. */
    private void resumeClosing() {
        Runnable action = closeAfterSave;
        closeAfterSave = null;
        if (action != null && mayClose(action)) {
            action.run();
        }
    }

    /** The screen cannot be used during a save or a question. Afterwards the focus goes back to where it was. */
    private void updateContent() {
        boolean disable = saving || promptBar.isVisible();
        if (disable && !content.isDisabled()) {
            focusBefore = root.getScene().getFocusOwner();
            // Something here has to keep the focus, or the shortcuts would stop working.
            root.requestFocus();
        }
        content.setDisable(disable);
        if (!disable && focusBefore != null) {
            focusBefore.requestFocus();
            focusBefore = null;
        }
    }

    private void showSaved(Vault saved, UUID select, String done) {
        vault = saved;
        closeForm();
        refreshList(select);
        if (select != null && selected() == null) {
            // The search hides the entry that was just saved, which would make it look lost.
            searchField.clear();
            refreshList(select);
        }
        showStatus(done);
    }

    // Questions are asked inside the window, so that locking always hides them too.

    private void ask(String question, String yes, Runnable action) {
        promptLabel.setText(question);
        promptYes.setText(yes);
        promptYes.setOnAction(event -> answer(action));
        promptCancel.setOnAction(event -> answer(() -> { }));
        show(promptOther, false);
        show(promptBar, true);
        updateContent();
        promptCancel.requestFocus();
    }

    private void offerOther(String text, Runnable action) {
        promptOther.setText(text);
        promptOther.setOnAction(event -> answer(action));
        show(promptOther, true);
    }

    private void answer(Runnable action) {
        show(promptBar, false);
        updateContent();
        action.run();
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    // Locking and closing

    @FXML
    private void lock() {
        if (mayClose(() -> window.lock("Locked."))) {
            window.lock("Locked.");
        }
    }

    /**
     * True if nothing would be lost. Otherwise asks, and runs the action if the user agrees. During a
     * save it waits, because only the result of the save tells whether there is anything to ask.
     */
    boolean mayClose(Runnable action) {
        if (saving) {
            closeAfterSave = action;
            return false;
        }
        if (fileMissing) {
            ask("The vault file is missing. If you continue, the entries in this window are lost.",
                    "Lose them and continue", action);
            return false;
        }
        if (entryFormController.hasChanges()) {
            ask("You have unsaved changes.", "Discard and continue", action);
            return false;
        }
        return true;
    }

    /** Empties the screen. The window closes the session. */
    void clear() {
        closed = true;
        vault = Vault.empty();
        searchField.clear();
        refreshList(null);
        entryFormController.clear();
    }

    void showStatus(String text) {
        statusLabel.setText(text);
        statusLabel.pseudoClassStateChanged(ERROR, false);
    }

    void showError(String text) {
        statusLabel.setText(text);
        statusLabel.pseudoClassStateChanged(ERROR, true);
    }
}
