package in.ironline.ui;

import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.geometry.Side;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class RecordsTable<T> extends VBox {
    private final TableView<T> table = new TableView<>();
    private final javafx.collections.ObservableList<T> backing;
    private final FilteredList<T> filtered;
    private final Label count = Ui.label("", "muted");
    private final String noun;
    private final List<RowCommand<T>> contextCommands = new ArrayList<>();
    private Consumer<T> onDoubleClick;
    private final ContextMenu actionsMenu = new ContextMenu();

    RecordsTable(List<T> rows, String noun, String emptyTitle, String emptyDescription) {
        super(0);
        this.noun = noun;
        getStyleClass().add("table-panel");
        backing = FXCollections.observableArrayList(rows);
        filtered = new FilteredList<>(backing);
        SortedList<T> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.widthProperty().addListener((ignored, before, after) -> resizeColumns());
        table.setFixedCellSize(40);
        table.setMinHeight(144);
        table.setAccessibleText(noun + " records");
        table.setId("records-table");
        table.getStyleClass().add("record-table");
        table.setPlaceholder(rows.isEmpty() ? Ui.empty(emptyTitle, emptyDescription)
                : Ui.empty("No matching " + noun, "Try a different search or filter."));
        VBox.setVgrow(table, Priority.ALWAYS);
        filtered.addListener((javafx.collections.ListChangeListener<T>) change -> updateCount());
        updateCount();
        installRowFactory();
        table.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.CONTEXT_MENU && !(event.isShiftDown() && event.getCode() == KeyCode.F10)) return;
            T selected = table.getSelectionModel().getSelectedItem();
            if (selected == null || contextCommands.isEmpty()) return;
            prepareActions(selected);
            actionsMenu.show(table, Side.TOP, 12, 32);
            event.consume();
        });
    }

    @SafeVarargs
    final void columns(TableColumn<T, ?>... columns) {
        table.getColumns().setAll(columns);
        resizeColumns();
    }

    private void resizeColumns() {
        double required = table.getColumns().stream().filter(TableColumn::isVisible)
                .mapToDouble(TableColumn::getMinWidth).sum() + 20;
        var policy = table.getWidth() >= required
                ? TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS : TableView.UNCONSTRAINED_RESIZE_POLICY;
        if (table.getColumnResizePolicy() != policy) table.setColumnResizePolicy(policy);
    }

    void defaultSort(TableColumn<T, ?> column, TableColumn.SortType direction) {
        column.setSortType(direction);
        table.getSortOrder().add(column);
    }

    void filter(Predicate<T> predicate) { filtered.setPredicate(predicate); }

    void replaceRows(List<T> rows) { backing.setAll(rows); }

    Button action(String title, Glyph icon, String style, Consumer<T> onAction) {
        contextCommands.add(new RowCommand<>(title, icon, style, onAction));
        Button button = Ui.button(title, icon, style, () -> {
            T item = table.getSelectionModel().getSelectedItem();
            if (item != null) onAction.accept(item);
        });
        button.getStyleClass().add("record-action");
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
            row.setOnContextMenuRequested(event -> {
                if (event.isKeyboardTrigger() || row.isEmpty() || contextCommands.isEmpty()) return;
                T selected = row.getItem();
                table.getSelectionModel().select(selected);
                prepareActions(selected);
                actionsMenu.show(row, event.getScreenX(), event.getScreenY());
                event.consume();
            });
            row.setOnMouseClicked(event -> {
                if (actionsMenu.isShowing()) actionsMenu.hide();
                if (!row.isEmpty() && event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && onDoubleClick != null) {
                    onDoubleClick.accept(row.getItem());
                }
            });
            return row;
        });
    }

    private void prepareActions(T record) {
        actionsMenu.getItems().setAll(contextCommands.stream().map(command -> {
            MenuItem item = new MenuItem(command.title(), command.icon() == null ? null : command.icon().draw(15));
            if ("quiet-danger".equals(command.style())) item.getStyleClass().add("menu-danger");
            item.setOnAction(event -> command.action().accept(record));
            return item;
        }).toList());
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
        if (filtered.size() <= 7) {
            double height = Math.max(144, 44 + filtered.size() * table.getFixedCellSize());
            table.setPrefHeight(height);
            table.setMaxHeight(Region.USE_PREF_SIZE);
            setMaxHeight(Region.USE_PREF_SIZE);
        } else {
            table.setPrefHeight(Region.USE_COMPUTED_SIZE);
            table.setMaxHeight(Double.MAX_VALUE);
            setMaxHeight(Double.MAX_VALUE);
        }
    }

    private record RowCommand<T>(String title, Glyph icon, String style, Consumer<T> action) {}
}
