package in.ironline.ui;

import in.ironline.model.GymException;
import in.ironline.service.Formats;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.function.Function;

final class Ui {
    private static final DateTimeFormatter STRICT_DATE = Formats.DATE.withResolverStyle(ResolverStyle.STRICT);

    private Ui() {}

    static Label label(String text, String style) {
        Label label = new Label(text);
        if (!style.isBlank()) label.getStyleClass().add(style);
        return label;
    }

    static Label wrapped(String text, String style) {
        Label label = label(text, style);
        label.setWrapText(true);
        return label;
    }

    static Button button(String text, Glyph icon, String style, Runnable action) {
        Button button = new Button(text);
        if (icon != null) button.setGraphic(icon.draw());
        if (!style.isBlank()) button.getStyleClass().add(style);
        button.setOnAction(event -> action.run());
        return button;
    }

    static HBox row(double gap, Node... nodes) {
        HBox row = new HBox(gap, nodes);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    static Region space() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    static VBox panel(String style, double gap, Node... nodes) {
        VBox pane = new VBox(gap, nodes);
        pane.getStyleClass().addAll("panel", style);
        return pane;
    }

    static Node empty(String title, String description) {
        VBox content = new VBox(7, Glyph.EMPTY.draw(), label(title, "empty-title"), wrapped(description, "muted"));
        content.getStyleClass().add("empty-content");
        content.setAlignment(Pos.CENTER);
        return content;
    }

    static void keepViewportLive(ScrollPane scroll) {
        // JavaFX caches the skin's viewport by default, including the text inside it.
        scroll.skinProperty().addListener((property, oldSkin, skin) -> {
            Node viewport = scroll.lookup(".viewport");
            if (viewport != null) viewport.setCache(false);
        });
    }

    static TextField field(String text, String prompt) {
        TextField field = new TextField(text == null ? "" : text);
        field.setPromptText(prompt);
        field.setMaxWidth(Double.MAX_VALUE);
        return field;
    }

    static <T> ComboBox<T> choice(List<T> items, String prompt, Function<T, String> toText) {
        ComboBox<T> box = new ComboBox<>();
        box.getItems().setAll(items);
        box.setPromptText(prompt);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : toText.apply(value); }
            @Override public T fromString(String value) { return null; }
        });
        return box;
    }

    static DatePicker date(LocalDate value) {
        DatePicker picker = new DatePicker(value);
        picker.setMaxWidth(Double.MAX_VALUE);
        picker.setPromptText("dd MMM yyyy");
        picker.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate date) { return date == null ? "" : Formats.date(date); }
            @Override public LocalDate fromString(String text) {
                try {
                    return parseDate(text);
                } catch (DateTimeParseException invalid) {
                    // Leave the typed text available for validation when the form is submitted.
                    return picker.getValue();
                }
            }
        });
        return picker;
    }

    static LocalDate readDate(DatePicker picker) throws GymException {
        try {
            return parseDate(picker.getEditor().getText());
        } catch (DateTimeParseException invalid) {
            throw new GymException("Enter a date such as 09 Dec 2026 or use the calendar.");
        }
    }

    private static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) return null;
        String clean = text.strip();
        try {
            return LocalDate.parse(clean, STRICT_DATE);
        } catch (DateTimeParseException invalidDisplayDate) {
            return LocalDate.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE);
        }
    }

    static <T, V> TableColumn<T, V> column(String title, double width, Function<T, V> value,
                                             Function<V, String> format, String style) {
        TableColumn<T, V> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setMinWidth(Math.min(width, 75));
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(value.apply(row.getValue())));
        column.setCellFactory(parent -> new TableCell<>() {
            @Override protected void updateItem(V item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item == null ? "—" : format.apply(item));
                setTooltip(!empty && item != null && getText() != null && getText().length() > 19
                        ? new Tooltip(getText()) : null);
            }
        });
        column.setReorderable(false);
        if (!style.isBlank()) column.getStyleClass().add(style);
        return column;
    }

    static <T> TableColumn<T, String> textColumn(String title, double width, Function<T, String> value) {
        TableColumn<T, String> column = column(title, width, value, Function.identity(), "");
        column.setComparator(String.CASE_INSENSITIVE_ORDER);
        return column;
    }

    static <T, V> TableColumn<T, V> chipColumn(String title, double width, Function<T, V> value,
                                                Function<V, String> color) {
        TableColumn<T, V> column = column(title, width, value, Object::toString, "");
        column.setCellFactory(parent -> new TableCell<>() {
            private final Label chip = label("", "chip");
            @Override protected void updateItem(V item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : chip);
                if (!empty && item != null) {
                    chip.setText(item.toString());
                    chip.getStyleClass().setAll("label", "chip", color.apply(item));
                }
            }
        });
        return column;
    }
}
