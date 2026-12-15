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
import in.ironline.service.RevenueReport;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Popup;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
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
        PAYMENTS("Payments", Glyph.PAYMENTS),
        REPORTS("Reports", Glyph.CHART),
        OPERATIONS("Operations", Glyph.SETTINGS);

        final String title;
        final Glyph icon;

        Section(String title, Glyph icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private static final double RAIL_EXPANDED = 194;
    private static final double RAIL_COLLAPSED = 66;

    private final GymApp app;
    private final StackPane shellRoot = new StackPane();
    private final BorderPane frame = new BorderPane();
    private final BorderPane main = new BorderPane();
    private record Sort(int column, TableColumn.SortType direction) {}
    private record Visit(Section section, boolean plans, String query, String filter, java.util.UUID selected,
                         List<Sort> sort, double scroll, RevenueReport.Range paymentRange, Revenue.Period revenuePeriod) {}
    private final java.util.Deque<Visit> back = new java.util.ArrayDeque<>();
    private final java.util.Deque<Visit> forward = new java.util.ArrayDeque<>();
    private final Button railToggle = new Button();
    private final Button previous = new Button("←");
    private final Button nextPage = new Button("→");
    private final ToggleButton plansLink = new ToggleButton("Plans", Glyph.PLANS.draw(18));
    private final Map<Section, ToggleButton> navigation = new EnumMap<>(Section.class);
    private final VBox navItemsBox = new VBox(6);
    private final Label notice = Ui.label("Ready", "save-notice");
    private final Label workspaceBadge = Ui.label("DEMO", "workspace-badge");
    private final Label alertsCount = Ui.label("", "alerts-count");
    private final TextField globalSearch = new TextField();
    private final Popup quickJumpPopup = new Popup();
    private final Popup alertsPopup = new Popup();
    private final Forms forms;
    private final RecordPages records;
    private final ReportsPage reportsPage;
    private OperationsPanel operationsPanel;

    private VBox sidebarDock;
    private MenuButton workspaceMenu;
    private Button alertsButton;
    private Section section = Section.DASHBOARD;
    private boolean showPlans;
    private Revenue.Period revenuePeriod = Revenue.Period.SIX;
    private boolean railCollapsed;
    private boolean suppressQuickSearch;
    private final Motion railMotion = new Motion();
    private final Motion pageMotion = new Motion();
    private final Motion searchMotion = new Motion();
    private final Motion alertsMotion = new Motion();
    private final Motion feedbackMotion = new Motion();
    private final Pane storageIcon = Glyph.DISK.draw(14);
    private List<JumpEntry> searchResults = List.of();
    private int selectedResult;
    private final VBox resultsPanel = new VBox(4);

    Shell(GymApp app) {
        this.app = app;
        forms = new Forms(app, this);
        records = new RecordPages(this);
        reportsPage = new ReportsPage(app, this);

        shellRoot.getStyleClass().add("app-shell");
        shellRoot.getChildren().add(frame);

        frame.getStyleClass().add("shell-frame");
        frame.setTop(topBar());
        frame.setLeft(sidebar());
        frame.setCenter(main);
        main.getStyleClass().add("main-stage");
        main.setBottom(statusBar());

        resultsPanel.getStyleClass().add("popover-card");
        app.applyAppearance(resultsPanel.getStylesheets());
        quickJumpPopup.getContent().add(resultsPanel);
        quickJumpPopup.setAutoHide(true);
        alertsPopup.setAutoHide(true);
        alertsPopup.setConsumeAutoHidingEvents(false);
        quickJumpPopup.setConsumeAutoHidingEvents(false);

        shellRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (app.liveLocked()) return;
            if (event.isAltDown() && (event.getCode() == KeyCode.LEFT || event.getCode() == KeyCode.RIGHT)) {
                if (event.getCode() == KeyCode.LEFT) travel(back, forward);
                else travel(forward, back);
                event.consume();
            } else if (event.isShortcutDown() && event.getCode() == KeyCode.K) {
                globalSearch.requestFocus();
                globalSearch.selectAll();
                updateQuickJump(globalSearch.getText());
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
    Revenue.Period revenuePeriod() { return revenuePeriod; }
    void revenuePeriod(Revenue.Period value) { revenuePeriod = value; }

    private HBox topBar() {
        Label word = Ui.label("GymStack", "brand-word");
        HBox brand = Ui.row(9, Glyph.mark(29), word);
        brand.getStyleClass().add("brand");
        brand.setMinWidth(Region.USE_PREF_SIZE);

        railToggle.setId("rail-toggle");
        railToggle.setGraphic(Glyph.SIDEBAR.draw(16));
        railToggle.getStyleClass().add("icon-pill-button");
        railToggle.setTooltip(new Tooltip("Toggle navigation labels"));
        railToggle.setAccessibleText("Toggle navigation sidebar");
        railToggle.setOnAction(e -> toggleRail());

        globalSearch.setId("global-search");
        globalSearch.setAccessibleText("Global quick search");
        globalSearch.getStyleClass().addAll("search-field", "global-search-field");
        globalSearch.setMinWidth(140);
        globalSearch.setPrefWidth(430);
        globalSearch.setMaxWidth(Double.MAX_VALUE);
        globalSearch.textProperty().addListener((obs, old, text) -> {
            if (!suppressQuickSearch) updateQuickJump(text);
        });
        globalSearch.setOnAction(e -> {
            if (quickJumpPopup.isShowing() && !searchResults.isEmpty()) openResult(selectedResult);
        });
        globalSearch.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!quickJumpPopup.isShowing() || searchResults.isEmpty()) return;
            if (e.getCode() == KeyCode.UP || e.getCode() == KeyCode.DOWN) {
                selectResult(Math.floorMod(selectedResult + (e.getCode() == KeyCode.DOWN ? 1 : -1), searchResults.size()));
                e.consume();
            }
        });

        Pane searchIcon = Glyph.SEARCH.draw(16);
        Label shortcut = Ui.label(isMac() ? "Cmd + K" : "Ctrl + K", "search-shortcut");
        shortcut.setMouseTransparent(true);
        StackPane searchBox = new StackPane(globalSearch, searchIcon, shortcut);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 13));
        StackPane.setAlignment(shortcut, Pos.CENTER_RIGHT);
        StackPane.setMargin(shortcut, new Insets(0, 8, 0, 0));
        var wideSearch = searchBox.widthProperty().greaterThan(340);
        shortcut.visibleProperty().bind(wideSearch);
        globalSearch.promptTextProperty().bind(javafx.beans.binding.Bindings.when(wideSearch)
                .then("Find a member, trainer, plan or payment…").otherwise("Find a record…"));
        var compactSearch = javafx.css.PseudoClass.getPseudoClass("compact");
        globalSearch.pseudoClassStateChanged(compactSearch, true);
        wideSearch.addListener((observable, previous, wide) ->
                globalSearch.pseudoClassStateChanged(compactSearch, !wide));
        searchBox.setMaxWidth(500);
        StackPane searchSlot = new StackPane(searchBox);
        searchSlot.setId("global-search-slot");
        HBox.setHgrow(searchSlot, Priority.ALWAYS);

        alertsButton = new Button();
        alertsButton.setId("alerts-button");
        alertsButton.getStyleClass().add("alerts-pill-button");
        alertsButton.setMinWidth(Region.USE_PREF_SIZE);
        alertsCount.setMouseTransparent(true);
        StackPane alertContent = new StackPane(Glyph.BELL.draw(21), alertsCount);
        alertContent.setPrefSize(36, 22);
        StackPane.setAlignment(alertsCount, Pos.TOP_RIGHT);
        alertsCount.setTranslateX(8);
        alertsCount.setTranslateY(-8);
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

        HBox identity = Ui.row(9, brand, railToggle);
        identity.setMinWidth(Region.USE_PREF_SIZE);
        historyButton(previous, "back", isMac() ? "Back (Option+Left)" : "Back (Alt+Left)", () -> travel(back, forward));
        historyButton(nextPage, "forward", isMac() ? "Forward (Option+Right)" : "Forward (Alt+Right)", () -> travel(forward, back));
        HBox history = Ui.row(5, previous, nextPage);
        HBox bar = Ui.row(12, identity, history, searchSlot, alertsButton, workspaceMenu, export);
        bar.getStyleClass().add("top-bar");
        shellRoot.widthProperty().addListener((obs, o, width) -> {
            boolean compact = width.doubleValue() > 0 && width.doubleValue() < 1100;
            if (compact && (o.doubleValue() >= 1100 || o.doubleValue() == 0) && !railCollapsed) setRailCollapsed(true, false);
            else if (width.doubleValue() >= 1200 && o.doubleValue() < 1200 && railCollapsed) setRailCollapsed(false, false);
        });
        return bar;
    }

    private VBox sidebar() {

        ToggleGroup group = new ToggleGroup();
        navItemsBox.getChildren().clear();
        navItemsBox.setFillWidth(true);
        for (Section item : Section.values()) {
            ToggleButton button = new ToggleButton(item.title, item.icon.draw(18));
            button.setId("nav-" + item.name().toLowerCase(Locale.ROOT));
            button.getStyleClass().add("nav-button");
            button.setAlignment(Pos.CENTER_LEFT);
            button.setMinWidth(0);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setAccessibleText(item.title);
            button.setTextOverrun(OverrunStyle.CLIP);
            button.setToggleGroup(group);
            button.setTooltip(new Tooltip(item.title));
            button.setOnAction(event -> {
                button.setSelected(true);
                navigate(item);
            });
            navigation.put(item, button);
            navItemsBox.getChildren().add(button);
        }

        plansLink.setId("nav-plans");
        plansLink.getStyleClass().add("nav-button");
        plansLink.setMaxWidth(Double.MAX_VALUE);
        plansLink.setMinWidth(0);
        plansLink.setTextOverrun(OverrunStyle.CLIP);
        plansLink.setAlignment(Pos.CENTER_LEFT);
        plansLink.setToggleGroup(group);
        plansLink.setTooltip(new Tooltip("Plans"));
        plansLink.setOnAction(e -> openPlans());
        navItemsBox.getChildren().add(navItemsBox.getChildren().indexOf(navigation.get(Section.REPORTS)), plansLink);
        plansLink.setGraphic(Glyph.LAYERS.draw(18));
        Button settings = Ui.button("Settings", Glyph.SETTINGS, "rail-shortcut", forms::workspaceSettings);
        settings.setId("workspace-settings");
        settings.setMaxWidth(Double.MAX_VALUE);
        settings.setMinWidth(0);
        settings.setTooltip(new Tooltip("Workspace settings"));
        VBox tools = new VBox(settings);
        tools.getStyleClass().add("sidebar-tools");
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        sidebarDock = new VBox(navItemsBox, spacer, tools);
        sidebarDock.getStyleClass().add("sidebar");
        sidebarDock.setPrefWidth(RAIL_EXPANDED);
        sidebarDock.setMinWidth(Region.USE_PREF_SIZE);
        sidebarDock.setMaxWidth(Region.USE_PREF_SIZE);
        BorderPane.setMargin(sidebarDock, new Insets(0, 0, 0, 0));
        return sidebarDock;
    }

    private HBox statusBar() {
        HBox bar = Ui.row(8, Ui.label("Stored on this device", "muted"), Ui.space(), storageIcon, notice);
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
        double target = collapsed ? RAIL_COLLAPSED : RAIL_EXPANDED;
        double start = sidebarDock.getWidth() > 0 ? sidebarDock.getWidth() : sidebarDock.getPrefWidth();
        double distance = Math.abs(target - start) / (RAIL_EXPANDED - RAIL_COLLAPSED);
        sidebarDock.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("collapsed"), collapsed);
        railToggle.setAccessibleText(collapsed ? "Expand navigation sidebar" : "Collapse navigation sidebar");
        railMotion.move(sidebarDock.prefWidthProperty(), start, target,
                animate ? Motion.RAIL_MS * Math.min(1, distance) : 0);
    }

    void openOperations() {
        if (app.liveLocked()) app.restrictToOperations();
        else navigate(Section.OPERATIONS);
    }

    Node operationsPage() {
        section = Section.OPERATIONS;
        if (operationsPanel == null) operationsPanel = new OperationsPanel(app, this);
        return operationsPanel.open();
    }

    void detachOperationsPage() {
        if (section == Section.OPERATIONS) main.setCenter(null);
    }

    void closeOperations() {
        if (operationsPanel != null) operationsPanel.close();
        operationsPanel = null;
    }

    void ownerUnlocked() {
        if (operationsPanel != null) operationsPanel.ownerUnlocked();
    }

    void refresh() {
        render(false);
    }

    void navigate(Section next) {
        boolean changed = section != next || (next == Section.MEMBERSHIPS && showPlans);
        if (changed) remember();
        if (changed && next == Section.MEMBERSHIPS) showPlans = false;
        if (changed && next == Section.PAYMENTS) records.paymentRange(null);
        section = next;
        if (changed) render(false);
    }

    void showMembers(String statusFilter) {
        remember();
        records.membersFilter(statusFilter);
        section = Section.MEMBERS;
        render(false);
    }

    void showExpiring() {
        showMemberships(Membership.Status.EXPIRING.toString());
    }

    void showPayments(RevenueReport.Range range) {
        remember();
        records.paymentRange(range);
        section = Section.PAYMENTS;
        render(false);
    }

    void showMemberships(String statusFilter) {
        remember();
        records.membershipsFilter(statusFilter);
        section = Section.MEMBERSHIPS;
        showPlans = false;
        render(false);
    }

    void switchPlanView(boolean plans) {
        if (showPlans == plans) return;
        remember();
        showPlans = plans;
        render(true);
    }

    private void openPlans() {
        if (section == Section.MEMBERSHIPS && showPlans) { plansLink.setSelected(true); return; }
        remember();
        section = Section.MEMBERSHIPS;
        showPlans = true;
        render(false);
    }

    private void historyButton(Button button, String id, String label, Runnable action) {
        button.setId("history-" + id);
        button.setAccessibleText(label);
        button.setTooltip(new Tooltip(label));
        button.getStyleClass().add("history-button");
        button.setOnAction(e -> action.run());
    }

    private Visit visit() {
        TextField query = (TextField) main.lookup("#record-search");
        ComboBox<?> filter = (ComboBox<?>) main.lookup("#record-filter");
        TableView<?> table = (TableView<?>) main.lookup("#records-table");
        List<Sort> order = new ArrayList<>();
        if (table != null) table.getSortOrder().forEach(column ->
                order.add(new Sort(table.getColumns().indexOf(column), column.getSortType())));
        ScrollPane scroll = (ScrollPane) main.lookup(".dashboard-scroll");
        return new Visit(section, showPlans, query == null ? "" : query.getText(),
                filter == null ? "" : String.valueOf(filter.getValue()),
                table == null ? null : recordId(table.getSelectionModel().getSelectedItem()), order,
                scroll == null ? 0 : scroll.getVvalue(), records.paymentRange(), revenuePeriod);
    }

    private void remember() {
        back.push(visit());
        if (back.size() > 64) back.removeLast();
        forward.clear();
    }

    private void travel(java.util.Deque<Visit> source, java.util.Deque<Visit> destination) {
        if (source.isEmpty()) return;
        quickJumpPopup.hide();
        alertsPopup.hide();
        destination.push(visit());
        Visit target = source.pop();
        section = target.section();
        showPlans = target.plans();
        records.restorePaymentRange(target.paymentRange());
        revenuePeriod = target.revenuePeriod();
        render(false);
        TextField query = (TextField) main.lookup("#record-search");
        if (query != null) {
            ComboBox<?> filter = (ComboBox<?>) main.lookup("#record-filter");
            filter.getSelectionModel().select(filter.getItems().indexOf(target.filter()));
            query.setText(target.query());
            restoreTable((TableView<?>) main.lookup("#records-table"), target);
        }
        ScrollPane scroll = (ScrollPane) main.lookup(".dashboard-scroll");
        if (scroll != null) scroll.setVvalue(target.scroll());
    }

    private static <T> void restoreTable(TableView<T> table, Visit visit) {
        table.getSortOrder().clear();
        for (Sort sort : visit.sort()) {
            TableColumn<T, ?> column = table.getColumns().get(sort.column());
            column.setSortType(sort.direction());
            table.getSortOrder().add(column);
        }
        if (visit.selected() == null) return;
        for (int index = 0; index < table.getItems().size(); index++) {
            if (visit.selected().equals(recordId(table.getItems().get(index)))) {
                table.getSelectionModel().select(index);
                table.scrollTo(index);
                break;
            }
        }
    }

    private static java.util.UUID recordId(Object item) {
        return switch (item) {
            case in.ironline.model.Person person -> person.id();
            case Membership term -> term.id();
            case Plan plan -> plan.id();
            case Payment payment -> payment.id();
            case null, default -> null;
        };
    }

    private void render(boolean focusPlanTab) {
        if (app.liveLocked()) return;
        if (section != Section.OPERATIONS) closeOperations();
        boolean dashboard = section == Section.DASHBOARD;
        shellRoot.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("overview"), dashboard);
        plansLink.getToggleGroup().selectToggle(section == Section.MEMBERSHIPS && showPlans ? plansLink : navigation.get(section));
        previous.setDisable(back.isEmpty());
        nextPage.setDisable(forward.isEmpty());
        GymOverview summary = new GymOverview(data(), today());
        updateAlertsBadge(summary);

        Node page = switch (section) {
            case DASHBOARD -> Dashboard.build(this, summary);
            case MEMBERS -> records.members(summary);
            case TRAINERS -> records.trainers(summary);
            case MEMBERSHIPS -> showPlans ? records.plans() : records.memberships(summary);
            case PAYMENTS -> records.payments();
            case REPORTS -> reportsPage.build();
            case OPERATIONS -> operationsPage();
        };
        Node outgoing = main.getCenter();
        boolean changedPage = outgoing != null && !java.util.Objects.equals(page.getId(), outgoing.getId());
        if (page != outgoing) main.setCenter(page);
        if (changedPage) pageMotion.move(page.opacityProperty(), .93, 1, Motion.PAGE_MS);

        if (focusPlanTab) {
            Platform.runLater(() -> {
                Node tab = page.lookup(showPlans ? "#plans-tab" : "#terms-tab");
                if (tab != null) tab.requestFocus();
            });
        }

    }

    private void updateAlertsBadge(GymOverview summary) {
        int count = summary.expiring().size();
        boolean showBadge = count > 0 && app.settings().renewalBadge();
        alertsButton.setAccessibleText("Renewals due within seven days: " + count);
        alertsCount.setText(showBadge ? Integer.toString(count) : "");
        alertsCount.setVisible(showBadge);
        alertsCount.setManaged(showBadge);
        alertsButton.getStyleClass().remove("has-alerts");
        if (showBadge) alertsButton.getStyleClass().add("has-alerts");
    }

    void workspaceChanged() {
        closeOperations();
        updateWorkspaceControl();
        back.clear();
        forward.clear();
        records.clearFilters();
        reportsPage.resetDefaults();
        revenuePeriod = Revenue.Period.SIX;
        section = Section.DASHBOARD;
        showPlans = false;
        refresh();
        notice(app.demo() ? "Demo workspace opened." : "Live workspace opened.", false);
    }

    private void chooseAppearance(boolean sage) {
        app.setSageAppearance(sage);
        app.applyAppearance(resultsPanel.getStylesheets());
    }

    private void updateWorkspaceControl() {
        boolean isDemo = app.demo();
        workspaceMenu.setText("Workspace");
        workspaceBadge.setText(isDemo ? "DEMO" : "LIVE");
        workspaceBadge.getStyleClass().removeAll("badge-demo", "badge-live");
        workspaceBadge.getStyleClass().add(isDemo ? "badge-demo" : "badge-live");
        workspaceMenu.setTooltip(new Tooltip(isDemo ? "Demonstration records" : "Live gym records"));
        workspaceMenu.getStyleClass().removeAll("demo-menu", "live-menu");
        workspaceMenu.getStyleClass().add(isDemo ? "demo-menu" : "live-menu");
        MenuItem switchMode = new MenuItem(isDemo ? "Switch to live workspace" : "Switch to demo workspace");
        switchMode.setOnAction(event -> app.switchWorkspace());
        MenuItem backupsItem = new MenuItem("Backups & restore…");
        backupsItem.setOnAction(event -> forms.backups());
        MenuItem importItem = new MenuItem("Import CSV…");
        importItem.setOnAction(event -> ImportExportDialog.openImport(app, this, null));
        javafx.scene.control.Menu csv = new javafx.scene.control.Menu("Export CSV");
        for (var entity : in.ironline.service.DataTransferService.EntityKind.values()) {
            MenuItem item = new MenuItem(entity.label() + " CSV…");
            item.setOnAction(event -> ImportExportDialog.exportSingleCsv(app, this, entity));
            csv.getItems().add(item);
        }
        MenuItem allCsv = new MenuItem("All CSV files to folder…");
        allCsv.setOnAction(event -> ImportExportDialog.exportAllCsvFolder(app, this));
        csv.getItems().addAll(new SeparatorMenuItem(), allCsv);
        var appearance = new javafx.scene.control.Menu("Appearance");
        var themeGroup = new ToggleGroup();
        var obsidian = new javafx.scene.control.RadioMenuItem("Obsidian");
        var sage = new javafx.scene.control.RadioMenuItem("Sage");
        obsidian.setToggleGroup(themeGroup);
        sage.setToggleGroup(themeGroup);
        themeGroup.selectToggle(app.sageAppearance() ? sage : obsidian);
        obsidian.setOnAction(event -> chooseAppearance(false));
        sage.setOnAction(event -> chooseAppearance(true));
        appearance.getItems().addAll(obsidian, sage);
        workspaceMenu.getItems().setAll(switchMode, backupsItem, importItem, csv, appearance);
        if (isDemo) {
            MenuItem reset = new MenuItem("Reset demo records…");
            reset.setOnAction(event -> forms.confirm("Reset demo records?",
                    "This saves a safety backup and replaces edits in the demo workspace with fresh sample records. Live records stay intact.",
                    "Reset demo", () -> {
                        app.store().createBackup(in.ironline.persistence.BackupEntry.Kind.SAFETY);
                        app.service().reset(DemoData.create(today()));
                    }, "Demo records reset.", this::closeOperations));
            workspaceMenu.getItems().add(reset);
        }
    }

    private void updateQuickJump(String query) {
        if (query == null || query.isBlank()) {
            searchResults = List.of();
            quickJumpPopup.hide();
            return;
        }
        GymOverview view = new GymOverview(data(), today());
        searchResults = collectHits(query.strip(), view);
        VBox panel = resultsPanel;
        panel.getChildren().clear();
        panel.setPrefWidth(Math.max(320, globalSearch.getWidth()));

        if (searchResults.isEmpty()) {
            panel.getChildren().add(Ui.wrapped("No matching records. Try a name, phone number or reference.", "search-empty"));
        } else {
            for (JumpEntry hit : searchResults) {
                Label title = Ui.label(hit.title(), "item-title");
                Label sub = Ui.label(hit.subtitle(), "muted");
                Label tag = Ui.label(hit.tag(), "jump-tag");
                VBox words = new VBox(2, title, sub);
                words.setMinWidth(0);
                HBox.setHgrow(words, Priority.ALWAYS);
                tag.setMinWidth(Region.USE_PREF_SIZE);
                HBox row = Ui.row(12, words, tag);
                row.getStyleClass().add("popover-row");
                int index = panel.getChildren().size();
                row.setOnMouseEntered(e -> selectResult(index));
                row.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) openResult(index); });
                panel.getChildren().add(row);
            }
        }
        if (!searchResults.isEmpty()) selectResult(0);
        Bounds bounds = globalSearch.localToScreen(globalSearch.getBoundsInLocal());
        if (bounds != null && app.stage().isShowing()) {
            if (!quickJumpPopup.isShowing()) {
                quickJumpPopup.show(globalSearch, bounds.getMinX(), bounds.getMaxY() + 6);
                searchMotion.move(panel.opacityProperty(), .88, 1, Motion.FEEDBACK_MS);
            }
        }
    }

    private void selectResult(int index) {
        selectedResult = index;
        for (int i = 0; i < resultsPanel.getChildren().size(); i++) {
            resultsPanel.getChildren().get(i).pseudoClassStateChanged(
                    javafx.css.PseudoClass.getPseudoClass("selected"), i == index);
        }
    }

    private void openResult(int index) {
        JumpEntry hit = searchResults.get(index);
        quickJumpPopup.hide();
        clearGlobalSearch();
        hit.action().run();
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
                hits.add(new JumpEntry(payment.receiptNumber(),
                        payment.memberName() + " · " + money(payment.amount(), payment.currencyCode()),
                        "Receipt", () -> forms.paymentDetails(payment)));
                if (hits.size() >= 7) return hits;
            }
        }
        for (Plan plan : data().plans()) {
            if (matches(query, plan.name(), plan.term().toString())) {
                hits.add(new JumpEntry(plan.name(), plan.term() + " · " + money(plan.fee(), plan.currencyCode()),
                        "Plan", this::openPlans));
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
        app.applyAppearance(panel.getStylesheets());
        panel.setPrefWidth(356);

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
            panel.getChildren().add(Ui.wrapped("No subscriptions expire in the next seven days.", "search-empty"));
        } else {
            for (Membership term : expiring.stream().limit(5).toList()) {
                long days = ChronoUnit.DAYS.between(today(), term.end());
                String remaining = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
                Label name = Ui.label(view.memberName(term), "item-title");
                Label sub = Ui.label(term.planName() + " · " + Formats.shortDate(term.end()), "muted");
                Label daysLbl = Ui.label(remaining, "renewal-days");
                Button renewBtn = Ui.button("Renew", null, "mini-accent", () -> {
                    alertsPopup.hide();
                    forms.renew(term);
                });
                VBox words = new VBox(2, name, sub);
                words.setMinWidth(0);
                name.setTooltip(new Tooltip(name.getText()));
                HBox.setHgrow(words, Priority.ALWAYS);
                renewBtn.setMinWidth(Region.USE_PREF_SIZE);
                if (days == 0) daysLbl.getStyleClass().add("renewal-today");
                HBox row = Ui.row(8, words, daysLbl, renewBtn);
                row.getStyleClass().addAll("popover-row", "alert-row");
                panel.getChildren().add(row);
            }
        }

        alertsPopup.getContent().setAll(panel);
        Bounds bounds = alertsButton.localToScreen(alertsButton.getBoundsInLocal());
        if (bounds != null && app.stage().isShowing()) {
            alertsPopup.show(alertsButton, bounds.getMaxX() - panel.prefWidth(-1), bounds.getMaxY() + 6);
            alertsMotion.move(panel.opacityProperty(), .88, 1, Motion.FEEDBACK_MS);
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
        boolean acknowledge = !error && !"Ready".equals(message);
        feedbackMotion.move(storageIcon.opacityProperty(), acknowledge ? 0.45 : 1, 1, Motion.FEEDBACK_MS);
    }

    private void exportRecords() {
        if (app.liveLocked()) return;
        GymData snapshot = data();
        LocalDate asOf = today();
        boolean demo = app.demo();
        saveText(app.stage(), "Export gym records", demo ? "gymstack-demo-records.txt" : "gymstack-gym-records.txt",
                () -> {
                    app.requireOwnerOperation();
                    String body = Reports.records(snapshot, asOf, demo);
                    app.auditProtected("Records text exported", demo ? "Demo workspace" : "Live workspace");
                    return body;
                });
    }

    void receiptPdf(Payment payment) { receiptPdf(payment, app.stage()); }

    void receiptPdf(Payment payment, Window owner) {
        if (app.liveLocked()) return;
        Membership membership = membershipFor(payment);
        Member member = membership == null ? null : data().members().stream()
                .filter(m -> m.id().equals(membership.memberId())).findFirst().orElse(null);
        boolean demo = app.demo();
        var settings = app.settings();
        saveBinary(owner, "Save PDF fee receipt", payment.receiptNumber() + ".pdf",
                new FileChooser.ExtensionFilter("PDF documents (*.pdf)", "*.pdf"),
                () -> {
                    app.requireStaffOperation();
                    byte[] bytes = in.ironline.service.PdfDocuments.receiptPdf(payment, membership, member, settings, demo);
                    app.auditProtected("Receipt PDF exported", payment.receiptNumber());
                    return bytes;
                });
    }

    void printReceipt(Payment payment, Window owner) {
        if (app.liveLocked()) return;
        try {
            app.requireStaffOperation();
        } catch (Exception denied) {
            notice(denied.getMessage(), true);
            return;
        }
        Membership membership = membershipFor(payment);
        Member member = membership == null ? null : data().members().stream()
                .filter(m -> m.id().equals(membership.memberId())).findFirst().orElse(null);
        app.auditProtected("Receipt printed", payment.receiptNumber());
        ReceiptPrinter.printReceipt(owner, payment, membership, member, app.settings(), app.demo(), this);
    }

    void receipt(Payment payment) { receipt(payment, app.stage()); }

    void receipt(Payment payment, Window owner) {
        if (app.liveLocked()) return;
        Membership membership = membershipFor(payment);
        boolean demo = app.demo();
        var settings = app.settings();
        saveText(owner, "Save text receipt", payment.receiptNumber() + ".txt",
                () -> {
                    app.requireStaffOperation();
                    String body = Reports.receipt(payment, membership, demo, settings);
                    app.auditProtected("Receipt text exported", payment.receiptNumber());
                    return body;
                });
    }

    private Membership membershipFor(Payment payment) {
        return data().memberships().stream()
                .filter(term -> term.id().equals(payment.membershipId())).findFirst().orElseThrow();
    }

    @FunctionalInterface interface ByteSupplier { byte[] get() throws Exception; }
    @FunctionalInterface interface TextSupplier { String get() throws Exception; }

    void saveBinary(Window owner, String title, String name, FileChooser.ExtensionFilter filter, ByteSupplier bytesSupplier) {
        if (app.liveLocked()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        Path defaultDir = Path.of(System.getProperty("user.home", "."));
        if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
        chooser.setInitialFileName(name);
        chooser.getExtensionFilters().add(filter);
        File destination = chooser.showSaveDialog(owner);
        if (destination == null) return;
        app.run(() -> {
            Reports.writeBytes(destination.toPath(), bytesSupplier.get());
            return destination.getName();
        }, saved -> notice("Saved " + saved, false), error -> notice("Export failed. " + error, true));
    }

    private void saveText(Window owner, String title, String name, TextSupplier body) {
        if (app.liveLocked()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        Path defaultDir = Path.of(System.getProperty("user.home", "."));
        if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
        chooser.setInitialFileName(name);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text documents (*.txt)", "*.txt"));
        File destination = chooser.showSaveDialog(owner);
        if (destination == null) return;
        app.run(() -> {
            Reports.write(destination.toPath(), body.get());
            return destination.getName();
        }, saved -> notice("Saved " + saved, false), error -> notice("Export failed. " + error, true));
    }

    private static boolean isMac() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("mac") || os.contains("darwin");
    }

    private record JumpEntry(String title, String subtitle, String tag, Runnable action) {}
}
