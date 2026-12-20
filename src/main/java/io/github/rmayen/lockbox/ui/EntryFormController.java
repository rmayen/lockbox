package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.logic.GeneratorOptions;
import io.github.rmayen.lockbox.logic.PasswordGenerator;
import io.github.rmayen.lockbox.logic.TextRules;
import io.github.rmayen.lockbox.vault.Entry;
import java.util.List;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

/** The form for adding or editing an entry, with the password generator. */
public final class EntryFormController {

    private static final double MARGIN = 12;

    @FXML private Parent root;
    @FXML private ScrollPane scroll;
    @FXML private VBox fields;
    @FXML private Label heading;
    @FXML private TextField titleField;
    @FXML private TextField usernameField;
    @FXML private PasswordField hiddenPassword;
    @FXML private TextField shownPassword;
    @FXML private ToggleButton showPassword;
    @FXML private ToggleButton showGenerator;
    @FXML private Parent generator;
    @FXML private Slider lengthSlider;
    @FXML private Label lengthLabel;
    @FXML private CheckBox lowercase;
    @FXML private CheckBox uppercase;
    @FXML private CheckBox digits;
    @FXML private CheckBox symbols;
    @FXML private Button generateButton;
    @FXML private TextField websiteField;
    @FXML private TextArea notesArea;
    @FXML private Button cancelButton;
    @FXML private Label problem;

    private final PasswordGenerator passwords = new PasswordGenerator();
    private Entry original = Entry.blank();
    private Consumer<Entry> onSave;
    private Runnable onCancel;

    @FXML
    private void initialize() {
        shownPassword.textProperty().bindBidirectional(hiddenPassword.textProperty());
        shownPassword.visibleProperty().bind(showPassword.selectedProperty());
        hiddenPassword.visibleProperty().bind(showPassword.selectedProperty().not());
        showPassword.textProperty().bind(
                showPassword.selectedProperty().map(shown -> shown ? "Hide" : "Show"));

        generator.visibleProperty().bind(showGenerator.selectedProperty());
        generator.managedProperty().bind(generator.visibleProperty());
        lengthSlider.setMin(GeneratorOptions.MIN_LENGTH);
        lengthSlider.setMax(GeneratorOptions.MAX_LENGTH);
        lengthSlider.setValue(GeneratorOptions.DEFAULT.length());
        lengthLabel.textProperty().bind(lengthSlider.valueProperty().map(value -> value.intValue() + " characters"));
        generateButton.disableProperty().bind(lowercase.selectedProperty().or(uppercase.selectedProperty())
                .or(digits.selectedProperty()).or(symbols.selectedProperty()).not());

        for (Node control : List.of(titleField, usernameField, hiddenPassword, shownPassword, showGenerator,
                lengthSlider, lowercase, generateButton, websiteField, notesArea)) {
            control.focusedProperty().addListener((property, old, focused) -> {
                if (focused) {
                    scrollTo(control);
                }
            });
        }
        notesArea.addEventFilter(KeyEvent.KEY_PRESSED, this::leaveNotes);
    }

    /** Scrolls just far enough to show a control that got the focus. A ScrollPane does this only for Tab. */
    private void scrollTo(Node control) {
        double viewport = scroll.getViewportBounds().getHeight();
        double hidden = fields.getHeight() - viewport;
        if (hidden <= 0) {
            return;
        }
        Bounds bounds = fields.sceneToLocal(control.localToScene(control.getBoundsInLocal()));
        double top = scroll.getVvalue() * hidden;
        top = Math.max(top, bounds.getMaxY() + MARGIN - viewport);
        top = Math.min(top, bounds.getMinY() - MARGIN);
        scroll.setVvalue(top / hidden);
    }

    /** Tab moves on from the notes, like in every other field, instead of being typed into them. */
    private void leaveNotes(KeyEvent event) {
        if (event.getCode() == KeyCode.TAB) {
            event.consume();
            (event.isShiftDown() ? websiteField : cancelButton).requestFocus();
        }
    }

    void init(Consumer<Entry> onSave, Runnable onCancel) {
        this.onSave = onSave;
        this.onCancel = onCancel;
    }

    void edit(Entry entry, boolean isNew) {
        original = entry;
        heading.setText(isNew ? "New entry" : "Edit entry");
        titleField.setText(entry.title());
        usernameField.setText(entry.username());
        hiddenPassword.setText(entry.password());
        websiteField.setText(entry.website());
        notesArea.setText(entry.notes());
        showPassword.setSelected(false);
        showGenerator.setSelected(false);
        problem.setText("");
        titleField.requestFocus();
    }

    void clear() {
        edit(Entry.blank(), true);
    }

    boolean hasChanges() {
        return root.isVisible() && !currentEntry().equals(original);
    }

    private Entry currentEntry() {
        return new Entry(original.id(), titleField.getText().strip(), usernameField.getText(),
                hiddenPassword.getText(), websiteField.getText().strip(), notesArea.getText());
    }

    @FXML
    void save() {
        Entry entry = currentEntry();
        if (entry.title().isEmpty()) {
            problem.setText("Give the entry a title.");
            titleField.requestFocus();
            return;
        }
        String text = String.join("", entry.title(), entry.username(), entry.password(), entry.website(),
                entry.notes());
        if (!TextRules.canBeStored(text)) {
            problem.setText("The entry contains a broken character. Type that text again.");
            return;
        }
        problem.setText("");
        onSave.accept(entry);
    }

    @FXML
    void cancel() {
        onCancel.run();
    }

    @FXML
    private void generate() {
        hiddenPassword.setText(passwords.generate(new GeneratorOptions((int) lengthSlider.getValue(),
                lowercase.isSelected(), uppercase.isSelected(), digits.isSelected(), symbols.isSelected())));
        showPassword.setSelected(true);
    }
}
