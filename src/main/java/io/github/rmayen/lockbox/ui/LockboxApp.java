package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.crypto.KdfSettings;
import java.nio.file.Path;
import java.time.Clock;
import javafx.application.Application;
import javafx.stage.Stage;

public final class LockboxApp extends Application {

    private MainWindow window;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Path suggested = Path.of(System.getProperty("user.home"), "vault.lockbox");
        window = new MainWindow(stage, new SystemClipboard(), Clock.systemUTC(), KdfSettings.DEFAULT, suggested);
        window.show();
    }

    @Override
    public void stop() {
        if (window != null) {
            window.close();
        }
    }
}
