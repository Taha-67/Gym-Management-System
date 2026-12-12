package in.ironline.ui;

import in.ironline.model.GymData;
import in.ironline.persistence.FileGymStore;
import in.ironline.service.DemoData;
import in.ironline.service.GymService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class GymApp extends Application {
    static final String STYLESHEET = Objects.requireNonNull(GymApp.class.getResource("gymstack.css")).toExternalForm();

    static {
        for (String fontFile : new String[]{"Inter-Regular.ttf", "Inter-Medium.ttf", "Inter-SemiBold.ttf"}) {
            try (var stream = GymApp.class.getResourceAsStream("fonts/" + fontFile)) {
                if (stream != null) Font.loadFont(stream, 13);
            } catch (IOException ignored) {
            }
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(action -> {
        Thread thread = new Thread(action, "gymstack-file-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final Clock clock = Clock.system(ZoneId.of("Asia/Kolkata"));
    private Path directory;
    private Stage stage;
    private Scene scene;
    private volatile AutoCloseable lock;
    private Shell shell;
    private GymService service;
    private WorkspaceSettings settings;
    private boolean demo;
    private boolean busy;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        start(stage, Path.of(getParameters().getNamed().getOrDefault("data-dir", "data")));
    }

    void start(Stage stage, Path dataDirectory) {
        this.stage = stage;
        directory = dataDirectory.toAbsolutePath().normalize();
        stage.setTitle("GymStack — Gym Management System");
        var icon = Glyph.mark(64);
        new Scene(icon, 64, 64).getStylesheets().add(STYLESHEET);
        icon.applyCss();
        icon.layout();
        SnapshotParameters transparent = new SnapshotParameters();
        transparent.setFill(Color.TRANSPARENT);
        stage.getIcons().add(icon.snapshot(transparent, null));
        stage.setMinWidth(960);
        stage.setMinHeight(600);
        stage.setOnCloseRequest(event -> {
            if (busy) {
                event.consume();
                if (shell != null) shell.notice("Please wait for the current file operation to finish.", false);
            }
        });
        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(28, 28);
        VBox loading = new VBox(14, Glyph.mark(42), Ui.label("Opening GymStack", "section-title"), progress);
        loading.setAlignment(Pos.CENTER);
        scene = new Scene(loading, Color.web("#101213"));
        scene.getStylesheets().add(STYLESHEET);
        stage.setScene(scene);
        WindowPreferences placement = new WindowPreferences(stage, directory.resolve("window.properties"));
        stage.setOnHiding(event -> {
            if (lock != null) placement.save();
        });
        placement.show();
        WindowsCaption.style(stage.getTitle());
        load();
    }

    private void load() {
        run(() -> {
            if (lock == null) lock = FileGymStore.lockDirectory(directory);
            Path marker = directory.resolve("workspace.txt");
            boolean startingDemo = !Files.exists(marker) || !"live".equals(Files.readString(marker).strip());
            return open(startingDemo);
        }, workspace -> {
            use(workspace);
            shell = new Shell(this);
            scene.setRoot(shell.root());
            shell.refresh();
            if (workspace.settingsUnreadable()) shell.notice("Workspace settings could not be read. Defaults are in use.", true);
        }, this::startupError);
    }

    private void startupError(String message) {
        VBox page = new VBox(14, Glyph.mark(42), Ui.label("Couldn’t open GymStack", "page-title"),
                Ui.wrapped(message, "form-error"), Ui.wrapped(directory.toString(), "muted"),
                Ui.row(10, Ui.button("Try again", null, "primary", this::load),
                        Ui.button("Close", null, "", Platform::exit)));
        page.getStyleClass().add("startup-error");
        scene.setRoot(page);
    }

    private Workspace open(boolean demo) throws IOException {
        GymService service = new GymService(new FileGymStore(directory, demo), clock,
                demo ? DemoData.create(LocalDate.now(clock)) : new GymData());
        WorkspaceSettings defaults = WorkspaceSettings.defaults(demo);
        try {
            return new Workspace(demo, service, WorkspaceSettings.load(settingsPath(demo), defaults), false);
        } catch (IOException unreadable) {
            return new Workspace(demo, service, defaults, true);
        }
    }

    private void use(Workspace workspace) {
        demo = workspace.demo();
        service = workspace.service();
        settings = workspace.settings();
    }

    private Path settingsPath(boolean demo) {
        return directory.resolve(demo ? "demo-settings.properties" : "live-settings.properties");
    }

    WorkspaceSettings settings() { return settings; }

    void saveSettings(WorkspaceSettings updated) throws IOException {
        updated.save(settingsPath(demo));
        settings = updated;
    }

    void switchWorkspace() {
        boolean target = !demo;
        run(() -> {
            Workspace next = open(target);
            Path marker = directory.resolve("workspace.txt");
            Path pending = Files.createTempFile(directory, "workspace-", ".tmp");
            try {
                Files.writeString(pending, target ? "demo" : "live");
                Files.move(pending, marker, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(pending);
            }
            return next;
        }, next -> {
            use(next);
            shell.workspaceChanged();
            if (next.settingsUnreadable()) shell.notice("Workspace settings could not be read. Defaults are in use.", true);
        }, message -> shell.notice(message, true));
    }

    <T> void run(Callable<T> action, Consumer<T> success, Consumer<String> failure) {
        if (busy) return;
        busy = true;
        if (shell != null) shell.setBusy(true);
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return action.call(); }
        };
        task.setOnSucceeded(event -> {
            finishJob();
            success.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            finishJob();
            Throwable problem = task.getException();
            failure.accept(problem.getMessage() == null ? "The operation could not finish." : problem.getMessage());
        });
        worker.execute(task);
    }

    private void finishJob() {
        busy = false;
        if (shell != null) shell.setBusy(false);
    }

    Stage stage() { return stage; }
    Path dataDirectory() { return directory; }
    GymService service() { return service; }
    boolean demo() { return demo; }

    @Override
    public void stop() throws Exception {
        worker.shutdown();
        if (lock != null) lock.close();
    }

    private record Workspace(boolean demo, GymService service, WorkspaceSettings settings, boolean settingsUnreadable) {}
}
