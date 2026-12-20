package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.FakeClipboard;
import io.github.rmayen.lockbox.TestClock;
import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.vault.Entry;
import io.github.rmayen.lockbox.vault.Vault;
import io.github.rmayen.lockbox.vault.VaultSession;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import javafx.scene.control.ListView;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

/**
 * Draws docs/screenshot.png from the running app with invented entries. The name keeps it out of the
 * normal test run. Run it with: ./mvnw test -Dtest=ScreenshotMaker
 */
class ScreenshotMaker extends ApplicationTest {

    @TempDir
    static Path folder;

    private Stage stage;
    private MainWindow window;

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        Vault vault = Vault.empty()
                .with(entry("Example Mail", "sam@example.com", "mail.example.com", "Recovery codes are in the safe."))
                .with(entry("Example Bank", "sam.sample", "bank.example", ""))
                .with(entry("Fake Forum", "not_a_real_user", "forum.example.org", ""))
                .with(entry("Made-up Music", "sam@example.com", "music.example.net", ""))
                .with(entry("Pretend Library", "card 0000 0000", "library.example", ""));
        VaultSession session = VaultSession.create(folder.resolve("demo.lockbox"),
                "not a real password".toCharArray(), new KdfSettings(KdfSettings.MIN_MEMORY_KIB, 1, 1));
        session.save(vault);
        window = new MainWindow(stage, new FakeClipboard(), new TestClock(), KdfSettings.DEFAULT, session.path());
        window.show();
        window.openVault(session);
    }

    private static Entry entry(String title, String username, String website, String notes) {
        return new Entry(UUID.randomUUID(), title, username, "fake-password", website, notes);
    }

    @AfterEach
    void closeWindow() {
        interact(() -> window.close());
    }

    @Test
    void draw() throws IOException {
        interact(() -> {
            ListView<?> list = lookup("#entryList").queryListView();
            list.getSelectionModel().select(1);
            list.requestFocus();
        });
        save(Path.of("docs", "screenshot.png"));
    }

    private void save(Path file) throws IOException {
        WritableImage[] drawn = new WritableImage[1];
        interact(() -> {
            drawn[0] = stage.getScene().snapshot(null);
        });
        int width = (int) drawn[0].getWidth();
        int height = (int) drawn[0].getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, drawn[0].getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(image, "png", file.toFile());
    }
}
