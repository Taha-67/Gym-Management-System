package in.ironline.ui;

import in.ironline.model.GymData;
import in.ironline.model.Member;
import in.ironline.model.Membership;
import in.ironline.model.Payment;
import in.ironline.model.Plan;
import in.ironline.model.Trainer;
import in.ironline.service.DemoData;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.Reports;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Popup;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static in.ironline.service.Formats.matches;
import static in.ironline.service.Formats.money;

final class Shell {
    enum Section {
        DASHBOARD("Dashboard", Glyph.DASHBOARD),
        MEMBERS("Members", Glyph.MEMBERS),
        TRAINERS("Trainers", Glyph.TRAINERS),
        MEMBERSHIPS("Memberships", Glyph.PLANS),
        PAYMENTS("Payments", Glyph.PAYMENTS);

        final String title;
        final Glyph icon;

        Section(String title, Glyph icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private static final double RAIL_EXPANDED = 204;
    private static final double RAIL_COLLAPSED = 66;
    private static final Interpolator EASE_OUT = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

    private final GymApp app;
    private final StackPane shellRoot = new StackPane();
    private final BorderPane frame = new BorderPane();
    private final BorderPane main = new BorderPane();
    private final Map<Section, ToggleButton> navigation = new EnumMap<>(Section.class);
    private final List<Label> collapsibleLabels = new ArrayList<>();
    private final Region activeNavPill = new Region();
    private final VBox navItemsBox = new VBox(6);
    private final Label breadcrumb = Ui.label("", "breadcrumb-last");
    private final Label notice = Ui.label("Ready", "save-notice");
    private final Label workspaceBadge = Ui.label("DEMO", "workspace-badge");
    private final Label alertsCount = Ui.label("", "alerts-count");
    private final TextField globalSearch = new TextField();
    private final Popup quickJumpPopup = new Popup();
    private final Popup alertsPopup = new Popup();
    private final Forms forms;
    private final RecordPages records;

    private VBox sidebarDock;
    private VBox workspaceFooter;
    private Label workspaceFooterNote;
    private MenuButton workspaceMenu;
    private Button alertsButton;
    private Section section = Section.DASHBOARD;
    private boolean showPlans;
    private boolean railCollapsed;
    private boolean suppressQuickSearch;
    private TranslateTransition pillSlide;

    Shell(GymApp app) {
        this.app = app;
        forms = new Forms(app, this);
        records = new RecordPages(this);

        shellRoot.getStyleClass().add("app-shell");
        shellRoot.getChildren().addAll(ambientBackdrop(), frame);

        frame.getStyleClass().add("shell-frame");
        frame.setTop(topBar());
        frame.setLeft(sidebar());
        frame.setCenter(main);
        main.getStyleClass().add("main-stage");
        main.setBottom(statusBar());

        quickJumpPopup.setAutoHide(true);
        alertsPopup.setAutoHide(true);

        shellRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.K) {
                globalSearch.requestFocus();
                globalSearch.selectAll();
                event.consume();
            } else if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                Node search = main.lookup("#record-search");
                if (search instanceof TextField field) {
                    field.requestFocus();
                    field.selectAll();
                } else {
                    globalSearch.requestFocus();
                    globalSearch.selectAll();
                }
                event.consume();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                quickJumpPopup.hide();
                alertsPopup.hide();
            }
        });
        updateWorkspaceControl();
    }

    Pane root() { return shellRoot; }
    GymData data() { return app.service().data(); }
    LocalDate today() { return app.service().today(); }
    Forms forms() { return forms; }
    boolean showPlans() { return showPlans; }
    Section currentSection() { return section; }

    private Pane ambientBackdrop() {
        Pane backdrop = new Pane();
        backdrop.getStyleClass().add("ambient-backdrop");
        backdrop.setMouseTransparent(true);

        Circle topGlow = new Circle(420);
        topGlow.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.rgb(122, 178, 48, 0.16)),
                new Stop(0.45, Color.rgb(52, 92, 42, 0.09)),
                new Stop(1, Color.TRANSPARENT)));
        topGlow.centerXProperty().bind(backdrop.widthProperty().multiply(0.24));
        topGlow.centerYProperty().bind(backdrop.heightProperty().multiply(0.14));

        Circle bottomGlow = new Circle(480);
        bottomGlow.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.rgb(44, 108, 66, 0.15)),
                new Stop(0.5, Color.rgb(22, 54, 34, 0.08)),
                new Stop(1, Color.TRANSPARENT)));
        bottomGlow.centerXProperty().bind(backdrop.widthProperty().multiply(0.84));
        bottomGlow.centerYProperty().bind(backdrop.heightProperty().multiply(0.82));

        backdrop.getChildren().addAll(topGlow, bottomGlow);
        return backdrop;
    }

    private HBox topBar() {
        Label word = Ui.label("GymStack", "brand-word");
        Label dot = Ui.label(".", "brand-dot");
        HBox wordmark = new HBox(0, word, dot);
        wordmark.setAlignment(Pos.BASELINE_LEFT);
        VBox brandText = new VBox(0, wordmark, Ui.label("GYM OS", "brand-sub"));

        HBox brand = Ui.row(10, Glyph.mark(34), brandText);
        brand.getStyleClass().add("brand");
        brand.setMinWidth(Region.USE_PREF_SIZE);

        Button railToggle = new Button();
        railToggle.setId("rail-toggle");
        railToggle.setGraphic(Glyph.SIDEBAR.draw(16));
        railToggle.getStyleClass().add("icon-pill-button");
        railToggle.setTooltip(new Tooltip("Toggle navigation labels"));
        railToggle.setAccessibleText("Toggle navigation sidebar");
        railToggle.setOnAction(e -> toggleRail());

        HBox crumb = Ui.row(6, Ui.label("Workspace", "muted"), Ui.label("/", "slash"), breadcrumb);
        crumb.getStyleClass().add("crumb-pill");
        crumb.setMinWidth(Region.USE_PREF_SIZE);

        globalSearch.setId("global-search");
        globalSearch.setPromptText("Search members, trainers, plans, receipts…   Ctrl+K");
        globalSearch.setAccessibleText("Global quick search");
        globalSearch.getStyleClass().addAll("search-field", "global-search-field");
        globalSearch.setMinWidth(140);
        globalSearch.setPrefWidth(300);
        globalSearch.setMaxWidth(380);
        globalSearch.textProperty().addListener((obs, old, text) -> {
            if (!suppressQuickSearch) updateQuickJump(text);
        });
        globalSearch.setOnAction(e -> openFirstQuickJump());

        StackPane searchBox = new StackPane(globalSearch, Glyph.SEARCH.draw(16));
        StackPane.setAlignment(searchBox.getChildren().get(1), Pos.CENTER_LEFT);
        StackPane.setMargin(searchBox.getChildren().get(1), new Insets(0, 0, 0, 13));
        HBox.setHgrow(searchBox, Priority.SOMETIMES);

        alertsButton = new Button();
        alertsButton.setId("alerts-button");
        alertsButton.getStyleClass().add("alerts-pill-button");
        alertsButton.setMinWidth(Region.USE_PREF_SIZE);
        alertsCount.setMouseTransparent(true);
        HBox alertContent = Ui.row(6, Glyph.BELL.draw(16), alertsCount);
        alertsButton.setGraphic(alertContent);
        alertsButton.setTooltip(new Tooltip("Upcoming renewals & alerts"));
        alertsButton.setAccessibleText("Upcoming renewals and alerts");
        alertsButton.setOnAction(e -> toggleAlertsPopover());

        workspaceMenu = new MenuButton();
        workspaceMenu.setId("workspace-menu");
        workspaceMenu.getStyleClass().add("workspace-menu");
        workspaceMenu.setGraphic(workspaceBadge);
        workspaceMenu.setMinWidth(Region.USE_PREF_SIZE);

        Button export = Ui.button("Export", Glyph.EXPORT, "secondary", this::exportRecords);
        export.setId("export-records");
        export.setMinWidth(Region.USE_PREF_SIZE);
        export.setTooltip(new Tooltip("Export workspace records to text"));

        HBox bar = Ui.row(10, brand, railToggle, crumb, searchBox, Ui.space(), alertsButton, workspaceMenu, export);
        bar.getStyleClass().add("top-bar");
        shellRoot.widthProperty().addListener((obs, o, width) -> {
            boolean compact = width.doubleValue() > 0 && width.doubleValue() < 1100;
            crumb.setVisible(!compact);
            crumb.setManaged(!compact);
            if (compact && !railCollapsed) setRailCollapsed(true, false);
            else if (!compact && railCollapsed && width.doubleValue() >= 1200) setRailCollapsed(false, false);
        });
        return bar;
    }

    private VBox sidebar() {
        Label navCaption = Ui.label("NAVIGATION", "navigation-caption");
        collapsibleLabels.add(navCaption);

        activeNavPill.getStyleClass().add("nav-active-pill");
        activeNavPill.setManaged(false);
        activeNavPill.setMouseTransparent(true);

        ToggleGroup group = new ToggleGroup();
        navItemsBox.getChildren().clear();
        navItemsBox.setFillWidth(true);
        for (Section item : Section.values()) {
            ToggleButton button = new ToggleButton(item.title, item.icon.draw(18));
            button.setId("nav-" + item.name().toLowerCase(Locale.ROOT));
            button.getStyleClass().add("nav-button");
            button.setAlignment(Pos.CENTER_LEFT);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setToggleGroup(group);
            button.setTooltip(new Tooltip(item.title));
            button.setOnAction(event -> {
                button.setSelected(true);
                navigate(item);
            });
            navigation.put(item, button);
            navItemsBox.getChildren().add(button);
        }

        StackPane navStack = new StackPane(activeNavPill, navItemsBox);
        navStack.setAlignment(Pos.TOP_LEFT);
        navItemsBox.heightProperty().addListener((obs, o, n) -> positionActivePill(false));

        workspaceFooterNote = Ui.label("", "workspace-description");
        Label footerCaption = Ui.label("ACTIVE DATA", "navigation-caption");
        collapsibleLabels.add(footerCaption);
        collapsibleLabels.add(workspaceFooterNote);
        workspaceFooter = new VBox(3, footerCaption, workspaceFooterNote);
        workspaceFooter.getStyleClass().add("workspace-box");

        sidebarDock = new VBox(12, navCaption, navStack, Ui.space(), workspaceFooter);
        sidebarDock.getStyleClass().add("sidebar");
        sidebarDock.setPrefWidth(RAIL_EXPANDED);
        sidebarDock.setMinWidth(RAIL_EXPANDED);
        sidebarDock.setMaxWidth(RAIL_EXPANDED);
        BorderPane.setMargin(sidebarDock, new Insets(4, 14, 12, 16));
        return sidebarDock;
    }

    private HBox statusBar() {
        HBox bar = Ui.row(8, Glyph.DISK.draw(14), Ui.label("Local atomic storage", "muted"),
                Ui.space(), notice);
        bar.getStyleClass().add("status-bar");
        notice.setId("save-notice");
        return bar;
    }

    private void toggleRail() {
        setRailCollapsed(!railCollapsed, true);
    }

    private void setRailCollapsed(boolean collapsed, boolean animate) {
        if (railCollapsed == collapsed) return;
        railCollapsed = collapsed;
        double target = railCollapsed ? RAIL_COLLAPSED : RAIL_EXPANDED;
        for (Section s : Section.values()) {
            ToggleButton btn = navigation.get(s);
            btn.setContentDisplay(railCollapsed ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT);
            btn.setAlignment(railCollapsed ? Pos.CENTER : Pos.CENTER_LEFT);
        }
        for (Label lbl : collapsibleLabels) {
            lbl.setVisible(!railCollapsed);
            lbl.setManaged(!railCollapsed);
        }
        workspaceFooter.setVisible(!railCollapsed);
        workspaceFooter.setManaged(!railCollapsed);

        if (!animate || reduceMotion()) {
            sidebarDock.setPrefWidth(target);
            sidebarDock.setMinWidth(target);
            sidebarDock.setMaxWidth(target);
            Platform.runLater(() -> positionActivePill(false));
            return;
        }
        Timeline anim = new Timeline(
                new KeyFrame(Duration.millis(180),
                        new KeyValue(sidebarDock.prefWidthProperty(), target, EASE_OUT),
                        new KeyValue(sidebarDock.minWidthProperty(), target, EASE_OUT),
                        new KeyValue(sidebarDock.maxWidthProperty(), target, EASE_OUT))
        );
        anim.setOnFinished(e -> positionActivePill(false));
        anim.play();
    }

    private void positionActivePill(boolean animate) {
        ToggleButton selected = navigation.get(section);
        if (selected == null) return;
        navItemsBox.applyCss();
        navItemsBox.layout();
        if (selected.getWidth() <= 0 || selected.getHeight() <= 0) {
            Platform.runLater(() -> positionActivePill(false));
            return;
        }
        double x = selected.getLayoutX();
        double y = selected.getLayoutY();
        double w = selected.getWidth();
        double h = selected.getHeight();
        activeNavPill.resizeRelocate(x, 0, w, h);
        if (pillSlide != null) pillSlide.stop();
        if (!animate || reduceMotion()) {
            activeNavPill.setTranslateY(y);
        } else {
            pillSlide = new TranslateTransition(Duration.millis(130), activeNavPill);
            pillSlide.setToY(y);
            pillSlide.setInterpolator(EASE_OUT);
            pillSlide.play();
        }
    }

    void refresh() {
        render(false, false);
    }

    void navigate(Section next) {
        boolean changed = section != next;
        if (changed && next == Section.MEMBERSHIPS) showPlans = false;
        section = next;
        if (changed) render(true, false);
    }

    void showMembers(String statusFilter) {
        records.membersFilter(statusFilter);
        section = Section.MEMBERS;
        render(true, false);
    }

    void showExpiring() {
        showMemberships(Membership.Status.EXPIRING.toString());
    }

    void showMemberships(String statusFilter) {
        records.membershipsFilter(statusFilter);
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
        updateAlertsBadge(summary);

        Node page = switch (section) {
            case DASHBOARD -> Dashboard.build(this, summary);
            case MEMBERS -> records.members(summary);
            case TRAINERS -> records.trainers(summary);
            case MEMBERSHIPS -> showPlans ? records.plans() : records.memberships(summary);
            case PAYMENTS -> records.payments(summary);
        };
        main.setCenter(page);
        positionActivePill(animate);

        if (focusPlanTab) {
            Platform.runLater(() -> {
                Node tab = page.lookup(showPlans ? "#plans-tab" : "#terms-tab");
                if (tab != null) tab.requestFocus();
            });
        }
        if (animate && !reduceMotion()) {
            page.setOpacity(0.0);
            page.setTranslateY(8);
            FadeTransition fade = new FadeTransition(Duration.millis(170), page);
            fade.setToValue(1.0);
            fade.setInterpolator(EASE_OUT);
            TranslateTransition lift = new TranslateTransition(Duration.millis(170), page);
            lift.setToY(0);
            lift.setInterpolator(EASE_OUT);
            new ParallelTransition(fade, lift).play();
        }
    }

    private void updateAlertsBadge(GymOverview summary) {
        int count = summary.expiring().size();
        alertsCount.setText(count > 0 ? Integer.toString(count) : "");
        alertsCount.setVisible(count > 0);
        alertsCount.setManaged(count > 0);
        alertsButton.getStyleClass().remove("has-alerts");
        if (count > 0) alertsButton.getStyleClass().add("has-alerts");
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
        boolean isDemo = app.demo();
        workspaceMenu.setText(isDemo ? "Demo workspace" : "Live workspace");
        workspaceBadge.setText(isDemo ? "DEMO" : "LIVE");
        workspaceBadge.getStyleClass().removeAll("badge-demo", "badge-live");
        workspaceBadge.getStyleClass().add(isDemo ? "badge-demo" : "badge-live");
        if (workspaceFooterNote != null) {
            workspaceFooterNote.setText(isDemo ? "Sample data · safe to test" : "Live data · data/gym.ser");
        }
        workspaceMenu.getStyleClass().removeAll("demo-menu", "live-menu");
        workspaceMenu.getStyleClass().add(isDemo ? "demo-menu" : "live-menu");
        MenuItem switchMode = new MenuItem(isDemo ? "Switch to live workspace" : "Switch to demo workspace");
        switchMode.setOnAction(event -> app.switchWorkspace());
        workspaceMenu.getItems().setAll(switchMode);
        if (isDemo) {
            MenuItem reset = new MenuItem("Reset demo records…");
            reset.setOnAction(event -> forms.confirm("Reset demo records?",
                    "This replaces all edits in the demo workspace with fresh sample records. Live records stay intact.",
                    "Reset demo", () -> app.service().reset(DemoData.create(today())), "Demo records reset."));
            workspaceMenu.getItems().add(reset);
        }
    }

    private void updateQuickJump(String query) {
        if (query == null || query.isBlank()) {
            quickJumpPopup.hide();
            return;
        }
        GymOverview view = new GymOverview(data(), today());
        List<JumpEntry> hits = collectHits(query.strip(), view);
        VBox panel = new VBox(4);
        panel.getStyleClass().add("popover-card");
        panel.setPrefWidth(Math.max(320, globalSearch.getWidth()));

        if (hits.isEmpty()) {
            panel.getChildren().add(Ui.label("No matching records for \"" + query.strip() + "\"", "muted"));
        } else {
            for (JumpEntry hit : hits) {
                Label title = Ui.label(hit.title(), "item-title");
                Label sub = Ui.label(hit.subtitle(), "muted");
                Label tag = Ui.label(hit.tag(), "jump-tag");
                HBox row = Ui.row(10, new VBox(1, title, sub), Ui.space(), tag);
                row.getStyleClass().add("popover-row");
                row.setOnMouseClicked(e -> {
                    quickJumpPopup.hide();
                    clearGlobalSearch();
                    hit.action().run();
                });
                panel.getChildren().add(row);
            }
        }
        quickJumpPopup.getContent().setAll(panel);
        Bounds bounds = globalSearch.localToScreen(globalSearch.getBoundsInLocal());
        if (bounds != null && app.stage().isShowing()) {
            quickJumpPopup.show(app.stage(), bounds.getMinX(), bounds.getMaxY() + 6);
        }
    }

    private void openFirstQuickJump() {
        String query = globalSearch.getText();
        if (query == null || query.isBlank()) return;
        List<JumpEntry> hits = collectHits(query.strip(), new GymOverview(data(), today()));
        if (!hits.isEmpty()) {
            quickJumpPopup.hide();
            clearGlobalSearch();
            hits.getFirst().action().run();
        }
    }

    private void clearGlobalSearch() {
        suppressQuickSearch = true;
        globalSearch.clear();
        suppressQuickSearch = false;
    }

    private List<JumpEntry> collectHits(String query, GymOverview view) {
        List<JumpEntry> hits = new ArrayList<>();
        for (Member member : data().members()) {
            if (matches(query, member.name(), member.shortCode(), member.phone(), view.trainerName(member))) {
                hits.add(new JumpEntry(member.name(), member.shortCode() + " · " + view.status(member),
                        "Member", () -> forms.memberDetails(member, view)));
                if (hits.size() >= 7) return hits;
            }
        }
        for (Trainer trainer : data().trainers()) {
            if (matches(query, trainer.name(), trainer.specialty(), trainer.shortCode())) {
                hits.add(new JumpEntry(trainer.name(), trainer.specialty() + " · "
                        + view.roster(trainer.id()).size() + "/" + trainer.capacity(),
                        "Trainer", () -> forms.trainerDetails(trainer, view)));
                if (hits.size() >= 7) return hits;
            }
        }
        for (Payment payment : data().payments().reversed()) {
            if (matches(query, payment.receiptNumber(), payment.memberName(), payment.planName())) {
                hits.add(new JumpEntry(payment.receiptNumber(), payment.memberName() + " · " + money(payment.amount()),
                        "Receipt", () -> forms.paymentDetails(payment)));
                if (hits.size() >= 7) return hits;
            }
        }
        for (Plan plan : data().plans()) {
            if (matches(query, plan.name(), plan.term().toString())) {
                hits.add(new JumpEntry(plan.name(), plan.term() + " · " + money(plan.fee()),
                        "Plan", () -> {
                            showPlans = true;
                            section = Section.MEMBERSHIPS;
                            render(true, false);
                        }));
                if (hits.size() >= 7) return hits;
            }
        }
        return hits;
    }

    private void toggleAlertsPopover() {
        if (alertsPopup.isShowing()) {
            alertsPopup.hide();
            return;
        }
        GymOverview view = new GymOverview(data(), today());
        List<Membership> expiring = view.expiring();
        VBox panel = new VBox(6);
        panel.getStyleClass().add("popover-card");
        panel.setPrefWidth(320);

        HBox head = Ui.row(8, Ui.label("Upcoming renewals", "section-title"), Ui.space());
        if (!expiring.isEmpty()) {
            Button viewAll = Ui.button("View all", Glyph.ARROW, "text-button", () -> {
                alertsPopup.hide();
                showExpiring();
            });
            head.getChildren().add(viewAll);
        }
        panel.getChildren().add(head);

        if (expiring.isEmpty()) {
            panel.getChildren().add(Ui.wrapped("All active memberships have more than 7 days remaining.", "muted"));
        } else {
            for (Membership term : expiring.stream().limit(5).toList()) {
                long days = ChronoUnit.DAYS.between(today(), term.end());
                String remaining = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
                Label name = Ui.label(view.memberName(term), "item-title");
                Label sub = Ui.label(term.planName() + " · " + term.end().format(Formats.SHORT_DATE), "muted");
                Label daysLbl = Ui.label(remaining, "renewal-days");
                Button renewBtn = Ui.button("Renew", null, "mini-accent", () -> {
                    alertsPopup.hide();
                    forms.renew(term);
                });
                HBox row = Ui.row(8, new VBox(1, name, sub), Ui.space(), daysLbl, renewBtn);
                row.getStyleClass().add("popover-row");
                panel.getChildren().add(row);
            }
        }

        alertsPopup.getContent().setAll(panel);
        Bounds bounds = alertsButton.localToScreen(alertsButton.getBoundsInLocal());
        if (bounds != null && app.stage().isShowing()) {
            alertsPopup.show(app.stage(), Math.max(12, bounds.getMaxX() - 320), bounds.getMaxY() + 6);
        }
    }

    void setBusy(boolean busy) {
        shellRoot.setDisable(busy);
        if (busy) notice("Working with local files…", false);
    }

    void notice(String message, boolean error) {
        notice.setText(message);
        notice.getStyleClass().remove("notice-error");
        if (error) notice.getStyleClass().add("notice-error");
        notice.setTooltip(new Tooltip(message));
        if (!error && !reduceMotion() && !"Ready".equals(message)) {
            notice.setOpacity(0.4);
            FadeTransition fade = new FadeTransition(Duration.millis(220), notice);
            fade.setToValue(1.0);
            fade.play();
        }
    }

    private void exportRecords() {
        GymData snapshot = data();
        LocalDate asOf = today();
        boolean demo = app.demo();
        saveText("Export gym records", demo ? "gymstack-demo-records.txt" : "gymstack-gym-records.txt",
                () -> Reports.records(snapshot, asOf, demo));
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

    static boolean reduceMotion() {
        return "1".equals(System.getenv("GYMSTACK_REDUCE_MOTION"))
                || "1".equals(System.getenv("IRONLINE_REDUCE_MOTION"));
    }

    private record JumpEntry(String title, String subtitle, String tag, Runnable action) {}
}
