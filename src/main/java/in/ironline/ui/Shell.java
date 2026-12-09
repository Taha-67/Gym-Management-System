package in.ironline.ui;

import in.ironline.model.GymData;
import in.ironline.model.Membership;
import in.ironline.model.Payment;
import in.ironline.service.DemoData;
import in.ironline.service.GymOverview;
import in.ironline.service.Reports;
import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

final class Shell {
    enum Section {
        DASHBOARD("Dashboard", Glyph.DASHBOARD), MEMBERS("Members", Glyph.MEMBERS),
        TRAINERS("Trainers", Glyph.TRAINERS), MEMBERSHIPS("Memberships", Glyph.PLANS),
        PAYMENTS("Payments", Glyph.PAYMENTS);

        final String title;
        final Glyph icon;

        Section(String title, Glyph icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private final GymApp app;
    private final BorderPane root = new BorderPane();
    private final BorderPane main = new BorderPane();
    private final Map<Section, ToggleButton> navigation = new EnumMap<>(Section.class);
    private final Label breadcrumb = Ui.label("", "breadcrumb-last");
    private final Label notice = Ui.label("Ready", "save-notice");
    private final Label workspaceText = Ui.label("", "workspace-description");
    private final Forms forms;
    private final RecordPages records;
    private MenuButton workspaceMenu;
    private Section section = Section.DASHBOARD;
    private boolean showPlans;

    Shell(GymApp app) {
        this.app = app;
        forms = new Forms(app, this);
        records = new RecordPages(this);
        root.setLeft(sidebar());
        root.setCenter(main);
        main.setTop(topBar());
        main.setBottom(statusBar());
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                Node search = main.lookup("#record-search");
                if (search instanceof TextField field) {
                    field.requestFocus();
                    field.selectAll();
                    event.consume();
                }
            }
        });
        updateWorkspaceControl();
    }

    BorderPane root() { return root; }
    GymData data() { return app.service().data(); }
    LocalDate today() { return app.service().today(); }
    Forms forms() { return forms; }
    boolean showPlans() { return showPlans; }

    private VBox sidebar() {
        HBox brand = Ui.row(11, Glyph.mark(),
                new VBox(1, Ui.label("GymStack", "brand-word"), Ui.label("Gym Management", "brand-sub")));
        brand.getStyleClass().add("brand");
        VBox nav = new VBox(4, Ui.label("WORKSPACE", "navigation-caption"));
        nav.getStyleClass().add("navigation");
        ToggleGroup group = new ToggleGroup();
        for (Section item : Section.values()) {
            ToggleButton button = new ToggleButton(item.title, item.icon.draw());
            button.setId("nav-" + item.name().toLowerCase(java.util.Locale.ROOT));
            button.getStyleClass().add("nav-button");
            button.setAlignment(Pos.CENTER_LEFT);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setToggleGroup(group);
            button.setOnAction(event -> {
                button.setSelected(true);
                navigate(item);
            });
            navigation.put(item, button);
            nav.getChildren().add(button);
        }
        workspaceMenu = new MenuButton();
        workspaceMenu.setId("workspace-menu");
        workspaceMenu.getStyleClass().add("workspace-menu");
        workspaceMenu.setMaxWidth(Double.MAX_VALUE);
        VBox workspace = new VBox(4, Ui.label("DATA WORKSPACE", "navigation-caption"),
                workspaceMenu, workspaceText);
        workspace.getStyleClass().add("workspace-box");
        VBox sidebar = new VBox(20, brand, nav, Ui.space(), workspace);
        sidebar.getStyleClass().add("sidebar");
        return sidebar;
    }

    private HBox topBar() {
        Button export = Ui.button("Export records", Glyph.EXPORT, "secondary", this::exportRecords);
        export.setId("export-records");
        HBox bar = Ui.row(10, Ui.label("Workspace", "muted"), Ui.label("/", "slash"), breadcrumb,
                Ui.space(), export);
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    private HBox statusBar() {
        HBox bar = Ui.row(7, Glyph.DISK.draw(), Ui.label("Local storage", "muted"),
                Ui.space(), notice);
        bar.getStyleClass().add("status-bar");
        notice.setId("save-notice");
        return bar;
    }

    void refresh() {
        render(false, false);
    }

    private void navigate(Section next) {
        boolean changed = section != next;
        if (changed && next == Section.MEMBERSHIPS) showPlans = false;
        section = next;
        if (changed) render(true, false);
    }

    void showExpiring() {
        records.membershipsFilter(Membership.Status.EXPIRING.toString());
        section = Section.MEMBERSHIPS;
        showPlans = false;
        render(true, false);
    }

    void switchPlanView(boolean plans) {
        if (showPlans == plans) return;
        showPlans = plans;
        render(false, true);
    }

    private void render(boolean animate, boolean focusPlanTab) {
        navigation.get(section).setSelected(true);
        breadcrumb.setText(section.title);
        GymOverview summary = new GymOverview(data(), today());
        Node page = switch (section) {
            case DASHBOARD -> Dashboard.build(this, summary);
            case MEMBERS -> records.members(summary);
            case TRAINERS -> records.trainers(summary);
            case MEMBERSHIPS -> showPlans ? records.plans() : records.memberships(summary);
            case PAYMENTS -> records.payments(summary);
        };
        main.setCenter(page);
        if (focusPlanTab) {
            javafx.application.Platform.runLater(() -> {
                Node tab = page.lookup(showPlans ? "#plans-tab" : "#terms-tab");
                if (tab != null) tab.requestFocus();
            });
        }
        if (animate && !reduceMotion()) {
            page.setOpacity(0.72);
            FadeTransition fade = new FadeTransition(Duration.millis(125), page);
            fade.setToValue(1);
            fade.play();
        }
    }

    void workspaceChanged() {
        updateWorkspaceControl();
        records.clearFilters();
        section = Section.DASHBOARD;
        showPlans = false;
        refresh();
        notice(app.demo() ? "Demo workspace opened." : "Live workspace opened.", false);
    }

    private void updateWorkspaceControl() {
        workspaceMenu.setText(app.demo() ? "Demo workspace" : "Live workspace");
        workspaceText.setText(app.demo() ? "Fictitious sample records" : "Your own local records");
        workspaceMenu.getStyleClass().removeAll("demo-menu", "live-menu");
        workspaceMenu.getStyleClass().add(app.demo() ? "demo-menu" : "live-menu");
        MenuItem switchMode = new MenuItem(app.demo() ? "Switch to live workspace" : "Switch to demo workspace");
        switchMode.setOnAction(event -> app.switchWorkspace());
        workspaceMenu.getItems().setAll(switchMode);
        if (app.demo()) {
            MenuItem reset = new MenuItem("Reset demo records…");
            reset.setOnAction(event -> forms.confirm("Reset demo records?",
                    "This replaces all edits in the demo workspace with fresh sample records. Live records stay intact.",
                    "Reset demo", () -> app.service().reset(DemoData.create(today())), "Demo records reset."));
            workspaceMenu.getItems().add(reset);
        }
    }

    void setBusy(boolean busy) {
        root.setDisable(busy);
        if (busy) notice("Working with local files…", false);
    }

    void notice(String message, boolean error) {
        notice.setText(message);
        notice.getStyleClass().remove("notice-error");
        if (error) notice.getStyleClass().add("notice-error");
        notice.setTooltip(new Tooltip(message));
    }

    private void exportRecords() {
        GymData snapshot = data();
        LocalDate asOf = today();
        boolean demo = app.demo();
        saveText("Export gym records", demo ? "gymstack-demo-records.txt" : "gymstack-gym-records.txt",
                () -> Reports.records(snapshot, asOf, demo));
    }

    static boolean reduceMotion() {
        return "1".equals(System.getenv("GYMSTACK_REDUCE_MOTION"))
                || "1".equals(System.getenv("IRONLINE_REDUCE_MOTION"));
    }

    void receipt(Payment payment) {
        Membership membership = data().memberships().stream()
                .filter(term -> term.id().equals(payment.membershipId())).findFirst().orElseThrow();
        boolean demo = app.demo();
        saveText("Save fee receipt", payment.receiptNumber() + ".txt", () -> Reports.receipt(payment, membership, demo));
    }

    private void saveText(String title, String name, java.util.function.Supplier<String> body) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialDirectory(app.dataDirectory().toFile());
        chooser.setInitialFileName(name);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text documents (*.txt)", "*.txt"));
        File destination = chooser.showSaveDialog(app.stage());
        if (destination == null) return;
        app.run(() -> {
            Reports.write(destination.toPath(), body.get());
            return destination.getName();
        }, saved -> notice("Saved " + saved, false), error -> notice("Export failed. " + error, true));
    }
}
