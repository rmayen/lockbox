package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.logic.AutoLock;
import io.github.rmayen.lockbox.logic.ClipboardGuard;
import io.github.rmayen.lockbox.logic.TextClipboard;
import io.github.rmayen.lockbox.vault.VaultSession;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** Owns the window, switches between the start and vault screens, and runs the lock and clipboard timers. */
final class MainWindow {

    static final Duration LOCK_AFTER = Duration.ofMinutes(5);
    static final Duration CLEAR_CLIPBOARD_AFTER = Duration.ofSeconds(20);

    private static final KeyCombination ENTER = new KeyCodeCombination(KeyCode.ENTER);

    private final Stage stage;
    private final Scene scene;
    private final KdfSettings kdf;
    private final AutoLock autoLock;
    private final ClipboardGuard clipboard;
    final BackgroundTasks tasks = new BackgroundTasks();
    // Not a JavaFX Timeline: that follows the display's frames, which may stop while the screen is off.
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            job -> new Thread(job, "lockbox-timer"));

    private Path vaultPath;
    private StartController startScreen;
    private VaultController vaultScreen;
    private VaultSession session;
    private String lateFailure;

    MainWindow(Stage stage, TextClipboard clipboard, Clock clock, KdfSettings kdf, Path suggestedPath) {
        this.stage = stage;
        this.kdf = kdf;
        this.vaultPath = suggestedPath;
        this.autoLock = new AutoLock(clock, LOCK_AFTER);
        this.clipboard = new ClipboardGuard(clipboard, clock, CLEAR_CLIPBOARD_AFTER);

        FXMLLoader loader = loader("start.fxml");
        scene = new Scene(load(loader), 960, 640);
        scene.getStylesheets().add(MainWindow.class.getResource("lockbox.css").toExternalForm());
        showStartScreen(loader.getController(), "");
        scene.addEventFilter(InputEvent.ANY, this::onInput);

    }

    void show() {
        stage.setTitle("lockbox");
        stage.setMinWidth(760);
        stage.setMinHeight(540);
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (vaultScreen != null && !vaultScreen.mayClose(stage::close)) {
                event.consume();
            }
        });
        stage.show();
        timer.scheduleWithFixedDelay(() -> Platform.runLater(this::tick), 1, 1, TimeUnit.SECONDS);
    }

    /** Called every second. */
    void tick() {
        if (clipboard.clearIfDue() && vaultScreen != null) {
            vaultScreen.showStatus("Clipboard cleared.");
        }
        lockIfIdle();
    }

    private void onInput(InputEvent event) {
        // Checked first, so that waking the computer locks the vault instead of counting as activity.
        if (lockIfIdle()) {
            event.consume();
        } else {
            autoLock.activity();
            pressFocusedButton(event);
        }
    }

    /**
     * Makes Enter press the focused button. On a Mac JavaFX ignores it there, and the default button of
     * the form would act instead.
     */
    private void pressFocusedButton(InputEvent event) {
        if (event.getEventType() == KeyEvent.KEY_PRESSED && ENTER.match((KeyEvent) event)
                && scene.getFocusOwner() instanceof ButtonBase button) {
            event.consume();
            button.fire();
        }
    }

    private boolean lockIfIdle() {
        if (vaultScreen == null || !autoLock.isDue()) {
            return false;
        }
        lock("Locked after " + LOCK_AFTER.toMinutes() + " minutes without activity.");
        return true;
    }

    void openVault(VaultSession opened) {
        session = opened;
        vaultPath = opened.path();
        autoLock.activity();
        FXMLLoader loader = loader("vault.fxml");
        scene.setRoot(load(loader));
        startScreen = null;
        vaultScreen = loader.getController();
        vaultScreen.init(this, opened, tasks, clipboard);
        if (lateFailure != null) {
            vaultScreen.showError(lateFailure);
            lateFailure = null;
        }
    }

    void lock(String message) {
        clipboard.clearNow();
        VaultSession closing = session;
        vaultScreen.clear();
        vaultScreen = null;
        session = null;
        tasks.run(closing::close);

        FXMLLoader loader = loader("start.fxml");
        scene.setRoot(load(loader));
        showStartScreen(loader.getController(), message);
    }

    /**
     * For a save that fails after the vault was locked. The message goes to the screen the user is on,
     * and from the start screen it is carried along to the next vault screen.
     */
    void reportLateFailure(String message) {
        if (vaultScreen != null) {
            vaultScreen.showError(message);
        } else {
            lateFailure = message;
            startScreen.showError(message);
        }
    }

    private void showStartScreen(StartController controller, String message) {
        startScreen = controller;
        controller.init(this, tasks, kdf, vaultPath, message);
    }

    /** Ends everything when the app exits. */
    void close() {
        timer.shutdownNow();
        clipboard.clearNow();
        if (session != null) {
            tasks.run(session::close);
            session = null;
        }
        tasks.close();
    }

    private static FXMLLoader loader(String name) {
        return new FXMLLoader(MainWindow.class.getResource(name));
    }

    private static Parent load(FXMLLoader loader) {
        try {
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
