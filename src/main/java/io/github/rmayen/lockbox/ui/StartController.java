package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.crypto.KdfSettings;
import io.github.rmayen.lockbox.logic.FailureMessage;
import io.github.rmayen.lockbox.logic.StartRules;
import io.github.rmayen.lockbox.vault.VaultSession;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** The first screen: open an existing vault or create a new one. */
public final class StartController {

    private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

    @FXML private VBox form;
    @FXML private RadioButton openChoice;
    @FXML private RadioButton createChoice;
    @FXML private TextField pathField;
    @FXML private PasswordField passwordField;
    @FXML private VBox repeatBox;
    @FXML private PasswordField repeatField;
    @FXML private Button submitButton;
    @FXML private ProgressIndicator progress;
    @FXML private Label message;

    private MainWindow window;
    private BackgroundTasks tasks;
    private KdfSettings kdf;

    void init(MainWindow window, BackgroundTasks tasks, KdfSettings kdf, Path path, String text) {
        this.window = window;
        this.tasks = tasks;
        this.kdf = kdf;

        repeatBox.visibleProperty().bind(createChoice.selectedProperty());
        repeatBox.managedProperty().bind(repeatBox.visibleProperty());
        createChoice.selectedProperty().addListener((property, old, creating) -> {
            submitButton.setText(creating ? "Create vault" : "Open vault");
            showMessage("", false);
        });
        pathField.setText(path.toString());
        (Files.exists(path) ? openChoice : createChoice).setSelected(true);
        showMessage(text, false);
        Platform.runLater(passwordField::requestFocus);
    }

    @FXML
    private void browse() {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("lockbox vault", "*.lockbox"));
        Window owner = form.getScene().getWindow();
        File file;
        if (createChoice.isSelected()) {
            chooser.setInitialFileName("vault.lockbox");
            file = chooser.showSaveDialog(owner);
        } else {
            file = chooser.showOpenDialog(owner);
        }
        if (file != null) {
            pathField.setText(file.getPath());
            passwordField.requestFocus();
        }
    }

    @FXML
    private void submit() {
        boolean creating = createChoice.isSelected();
        Optional<String> problem = StartRules.problem(
                creating, pathField.getText(), passwordField.getText(), repeatField.getText());
        if (problem.isPresent()) {
            showError(problem.get());
            return;
        }
        Path path;
        try {
            path = Path.of(pathField.getText().strip()).toAbsolutePath();
        } catch (InvalidPathException e) {
            showError("That is not a valid file name.");
            return;
        }

        char[] password = passwordField.getText().toCharArray();
        passwordField.clear();
        repeatField.clear();
        setBusy(true);
        tasks.run(() -> {
            try {
                return creating ? VaultSession.create(path, password, kdf) : VaultSession.open(path, password);
            } finally {
                Arrays.fill(password, ' ');
            }
        }, window::openVault, failure -> {
            setBusy(false);
            showError(FailureMessage.of(failure));
            passwordField.requestFocus();
        });
    }

    private void setBusy(boolean busy) {
        form.setDisable(busy);
        progress.setVisible(busy);
        if (busy) {
            showMessage("Deriving the key. This is slow on purpose.", false);
        }
    }

    void showError(String text) {
        showMessage(text, true);
    }

    private void showMessage(String text, boolean error) {
        message.setText(text);
        message.pseudoClassStateChanged(ERROR, error);
    }
}
