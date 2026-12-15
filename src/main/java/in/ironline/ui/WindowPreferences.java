package in.ironline.ui;

import javafx.animation.PauseTransition;
import javafx.beans.InvalidationListener;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Properties;

final class WindowPreferences {
    private final Stage stage;
    private final Path file;
    private final PauseTransition settle = new PauseTransition(Duration.millis(150));
    private Rectangle2D restored;
    private boolean maximized;
    private boolean sage;

    WindowPreferences(Stage stage, Path file) {
        this.stage = stage;
        this.file = file;
    }

    void show() {
        Properties saved = new Properties();
        try (var input = Files.newInputStream(file)) {
            saved.load(input);
        } catch (IOException | IllegalArgumentException ignored) {
            saved.clear();
        }
        sage = "sage".equals(saved.getProperty("appearance"));
        Rectangle2D requested = readBounds(saved);
        Rectangle2D work = workArea(requested);
        stage.setMinWidth(Math.min(stage.getMinWidth(), work.getWidth()));
        stage.setMinHeight(Math.min(stage.getMinHeight(), work.getHeight()));
        double width = Math.clamp(requested == null ? Math.min(1366, work.getWidth() - 32) : requested.getWidth(),
                stage.getMinWidth(), work.getWidth());
        double height = Math.clamp(requested == null ? Math.min(820, work.getHeight() - 36) : requested.getHeight(),
                stage.getMinHeight(), work.getHeight());
        double x = requested == null ? work.getMinX() + (work.getWidth() - width) / 2
                : Math.clamp(requested.getMinX(), work.getMinX(), work.getMaxX() - width);
        double y = requested == null ? work.getMinY() + (work.getHeight() - height) / 2
                : Math.clamp(requested.getMinY(), work.getMinY(), work.getMaxY() - height);
        restored = new Rectangle2D(x, y, width, height);
        maximized = !"false".equals(saved.getProperty("maximized"));
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(x);
        stage.setY(y);
        stage.show();
        // The decorated Windows frame chooses its own maximized work-area bounds at the monitor's DPI.
        if (maximized) {
            stage.setMaximized(true);
        } else {
            // Re-applying restored dimensions after show() ensures GTK honors saved size beyond minWidth.
            stage.setWidth(width);
            stage.setHeight(height);
        }

        // Glass can report position and size before it reports the native maximize/restore transition.
        settle.setOnFinished(event -> remember());
        InvalidationListener changed = observable -> settle.playFromStart();
        stage.xProperty().addListener(changed);
        stage.yProperty().addListener(changed);
        stage.widthProperty().addListener(changed);
        stage.heightProperty().addListener(changed);
        stage.maximizedProperty().addListener(changed);
        stage.iconifiedProperty().addListener(changed);
    }

    private void remember() {
        if (stage.isIconified() || stage.isFullScreen()) return;
        maximized = stage.isMaximized();
        if (!maximized) restored = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
    }

    boolean sage() { return sage; }

    void setSage(boolean enabled) {
        sage = enabled;
        save();
    }

    void save() {
        settle.stop();
        remember();
        Properties settings = new Properties();
        settings.setProperty("appearance", sage ? "sage" : "obsidian");
        settings.setProperty("maximized", Boolean.toString(maximized));
        settings.setProperty("x", Double.toString(restored.getMinX()));
        settings.setProperty("y", Double.toString(restored.getMinY()));
        settings.setProperty("width", Double.toString(restored.getWidth()));
        settings.setProperty("height", Double.toString(restored.getHeight()));
        try {
            Path pending = Files.createTempFile(file.getParent(), "window-", ".tmp");
            try {
                try (var output = Files.newOutputStream(pending)) {
                    settings.store(output, "GymStack window preferences");
                }
                Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(pending);
            }
        } catch (IOException ignored) {
            // Window preferences are optional, even when the data directory stops being writable.
        }
    }

    private static Rectangle2D readBounds(Properties saved) {
        try {
            double x = Double.parseDouble(saved.getProperty("x", ""));
            double y = Double.parseDouble(saved.getProperty("y", ""));
            double width = Double.parseDouble(saved.getProperty("width", ""));
            double height = Double.parseDouble(saved.getProperty("height", ""));
            if (Double.isFinite(x) && Double.isFinite(y)
                    && Double.isFinite(width) && width > 0 && Double.isFinite(height) && height > 0) {
                return new Rectangle2D(x, y, width, height);
            }
        } catch (NumberFormatException ignored) {
            // Missing or malformed geometry uses the current primary work area.
        }
        return null;
    }

    private static Rectangle2D workArea(Rectangle2D requested) {
        if (requested == null) return Screen.getPrimary().getVisualBounds();
        return Screen.getScreens().stream().map(Screen::getVisualBounds)
                .filter(work -> work.intersects(requested))
                .max(Comparator.comparingDouble(work -> intersectionArea(work, requested)))
                .orElseGet(() -> Screen.getPrimary().getVisualBounds());
    }

    private static double intersectionArea(Rectangle2D work, Rectangle2D bounds) {
        return (Math.min(work.getMaxX(), bounds.getMaxX()) - Math.max(work.getMinX(), bounds.getMinX()))
                * (Math.min(work.getMaxY(), bounds.getMaxY()) - Math.max(work.getMinY(), bounds.getMinY()));
    }
}
