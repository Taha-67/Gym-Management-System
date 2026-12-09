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
import javafx.stage.Screen;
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
    static final String STYLESHEET = Objects.requireNonNull(GymApp.class.getResource("ironline.css")).toExternalForm();

    private final ExecutorService worker = Executors.newSingleThreadExecutor(action -> {
        Thread thread = new Thread(action, "ironline-file-worker");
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
        stage.setTitle("Ironline — Gym Management System");
        var icon = Glyph.mark();
        new Scene(icon, 33, 33).getStylesheets().add(STYLESHEET);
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
        VBox loading = new VBox(13, Glyph.mark(), Ui.label("Opening Ironline", "section-title"), progress);
        loading.setAlignment(Pos.CENTER);
        var screen = Screen.getPrimary().getVisualBounds();
        scene = new Scene(loading, Math.min(1260, screen.getWidth() - 36),
                Math.min(790, screen.getHeight() - 38), Color.web("#0e1011"));
        scene.getStylesheets().add(STYLESHEET);
        stage.setScene(scene);
        stage.show();
        load();
    }

    private void load() {
        run(() -> {
            if (lock == null) lock = FileGymStore.lockDirectory(directory);
            Path marker = directory.resolve("workspace.txt");
            boolean startingDemo = !Files.exists(marker) || !"live".equals(Files.readString(marker).strip());
            return new Workspace(startingDemo, open(startingDemo));
        }, workspace -> {
            demo = workspace.demo();
            service = workspace.service();
            shell = new Shell(this);
            scene.setRoot(shell.root());
            shell.refresh();
        }, this::startupError);
    }

    private void startupError(String message) {
        VBox page = new VBox(14, Glyph.mark(), Ui.label("Couldn’t open Ironline", "page-title"),
                Ui.wrapped(message, "form-error"), Ui.wrapped(directory.toString(), "muted"),
                Ui.row(10, Ui.button("Try again", null, "primary", this::load),
                        Ui.button("Close", null, "", Platform::exit)));
        page.getStyleClass().add("startup-error");
        scene.setRoot(page);
    }

    private GymService open(boolean demo) throws IOException {
        return new GymService(new FileGymStore(directory, demo), clock,
                demo ? DemoData.create(LocalDate.now(clock)) : new GymData());
    }

    void switchWorkspace() {
        boolean target = !demo;
        run(() -> {
            GymService next = open(target);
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
            service = next;
            demo = target;
            shell.workspaceChanged();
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

    private record Workspace(boolean demo, GymService service) {}
}
