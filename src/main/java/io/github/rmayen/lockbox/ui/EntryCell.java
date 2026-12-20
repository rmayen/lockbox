package io.github.rmayen.lockbox.ui;

import io.github.rmayen.lockbox.vault.Entry;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.VBox;

/** A list row with the title over the username. */
final class EntryCell extends ListCell<Entry> {

    private final Label title = new Label();
    private final Label username = new Label();
    private final VBox box = new VBox(2, title, username);

    EntryCell() {
        title.getStyleClass().add("cell-title");
        username.getStyleClass().add("cell-username");
        // Without this a long title would widen the list instead of being shortened.
        setPrefWidth(0);
    }

    @Override
    protected void updateItem(Entry entry, boolean empty) {
        super.updateItem(entry, empty);
        setText(null);
        if (empty || entry == null) {
            setGraphic(null);
            return;
        }
        title.setText(entry.title());
        username.setText(entry.username());
        setGraphic(box);
    }
}
