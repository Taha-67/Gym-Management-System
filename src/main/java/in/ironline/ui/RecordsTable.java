package in.ironline.ui;

import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class RecordsTable<T> extends VBox {
    private final TableView<T> table = new TableView<>();
    private final FilteredList<T> filtered;
    private final Label count = Ui.label("", "muted");
    private final String noun;
    private final List<RowCommand<T>> contextCommands = new ArrayList<>();
    private Consumer<T> onDoubleClick;

    RecordsTable(List<T> rows, String noun, String emptyTitle, String emptyDescription) {
        super(0);
        this.noun = noun;
        getStyleClass().add("table-panel");
        filtered = new FilteredList<>(FXCollections.observableArrayList(rows));
        SortedList<T> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(46);
        table.setMinHeight(150);
        table.setAccessibleText(noun + " records");
        table.setId("records-table");
        table.setPlaceholder(rows.isEmpty() ? Ui.empty(emptyTitle, emptyDescription)
                : Ui.empty("No matching " + noun, "Try a different search or filter."));
        VBox.setVgrow(table, Priority.ALWAYS);
        filtered.addListener((javafx.collections.ListChangeListener<T>) change -> updateCount());
        updateCount();
        installRowFactory();
    }

    @SafeVarargs
    final void columns(TableColumn<T, ?>... columns) {
        table.getColumns().setAll(columns);
    }

    void defaultSort(TableColumn<T, ?> column, TableColumn.SortType direction) {
        column.setSortType(direction);
        table.getSortOrder().add(column);
    }

    void filter(Predicate<T> predicate) { filtered.setPredicate(predicate); }

    Button action(String title, Glyph icon, String style, Consumer<T> onAction) {
        contextCommands.add(new RowCommand<>(title, style, onAction));
        Button button = Ui.button(title, icon, style, () -> {
            T item = table.getSelectionModel().getSelectedItem();
            if (item != null) onAction.accept(item);
        });
        button.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        return button;
    }

    void details(Consumer<T> onOpen) {
        this.onDoubleClick = onOpen;
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && table.getSelectionModel().getSelectedItem() != null) {
                onOpen.accept(table.getSelectionModel().getSelectedItem());
                event.consume();
            }
        });
    }

    private void installRowFactory() {
        table.setRowFactory(parent -> {
            TableRow<T> row = new TableRow<>();
            ContextMenu menu = new ContextMenu();
            row.setOnContextMenuRequested(event -> {
                if (row.isEmpty() || contextCommands.isEmpty()) {
                    menu.hide();
                    return;
                }
                table.getSelectionModel().select(row.getItem());
                menu.getItems().clear();
                for (RowCommand<T> cmd : contextCommands) {
                    MenuItem item = new MenuItem(cmd.title);
                    if ("quiet-danger".equals(cmd.style)) item.getStyleClass().add("menu-danger");
                    item.setOnAction(e -> cmd.action.accept(row.getItem()));
                    menu.getItems().add(item);
                }
                menu.show(row, event.getScreenX(), event.getScreenY());
                event.consume();
            });
            row.setOnMouseClicked(event -> {
                if (menu.isShowing()) menu.hide();
                if (!row.isEmpty() && event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && onDoubleClick != null) {
                    onDoubleClick.accept(row.getItem());
                }
            });
            return row;
        });
    }

    void mount(Node tools, Node additionalFooter) {
        HBox footer = Ui.row(12, count, Ui.space());
        if (additionalFooter != null) footer.getChildren().add(additionalFooter);
        footer.getStyleClass().add("record-footer");
        getChildren().setAll(tools, table, footer);
    }

    private void updateCount() {
        String countLabel = filtered.size() + " " + noun;
        if (filtered.size() == 1) {
            countLabel = "1 " + (noun.equals("memberships") ? "membership" : noun.substring(0, noun.length() - 1));
        }
        count.setText(countLabel);
    }

    private record RowCommand<T>(String title, String style, Consumer<T> action) {}
}
