package in.ironline.ui;

import in.ironline.model.*;
import in.ironline.persistence.BackupEntry;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.RevenueReport;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.PixelFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIf;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIf("isDesktopEnabled")
class DesktopSmokeTest {
    private final AtomicReference<Throwable> fxError = new AtomicReference<>();
    private GymApp app;
    private Stage stage;

    static boolean isDesktopEnabled() {
        return Boolean.getBoolean("gymstack.desktopTest") || Boolean.getBoolean("ironline.desktopTest");
    }

    private static boolean screenshotsEnabled() {
        return Boolean.getBoolean("gymstack.desktopScreenshots") || Boolean.getBoolean("ironline.desktopScreenshots");
    }

    @Test
    @Timeout(120)
    void desktopWorkflowsPersistAndRenderAtLaptopSizes() throws Exception {
        Path evidence = Files.createDirectories(Path.of("target", "desktop-checks"));
        Path fixture = Files.createTempDirectory(evidence, "workspace-");
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
                fxError.compareAndSet(null, error);
                error.printStackTrace();
            });
        });
        try {
            open(fixture);
            if (Boolean.getBoolean("gymstack.sageTest")) {
                fx(() -> {
                    var appearance = root("#workspace-menu", MenuButton.class).getItems().stream()
                            .filter(item -> item.getText().equals("Appearance")).findFirst().orElseThrow();
                    ((javafx.scene.control.Menu) appearance).getItems().getLast().fire();
                    assertTrue(stage.getScene().getStylesheets().contains(GymApp.SAGE_STYLESHEET));
                    return null;
                });
            }
            var primaryVisual = fx(() -> javafx.stage.Screen.getPrimary().getVisualBounds());
            System.out.printf(Locale.ROOT, "Primary visual bounds: %.0fx%.0f%n",
                    primaryVisual.getWidth(), primaryVisual.getHeight());
            assertTrue(fx(stage::isMaximized), "A workspace without window preferences starts maximized");
            demoDashboardAndSearch(evidence);
            verifySharedPageHero();
            verifyOperations(evidence);
            switchWorkspace("Switch to live workspace", "Live workspace opened.");
            assertEquals(WorkspaceSettings.defaults(false), fx(app::settings));
            registerAndEdit(evidence);
            addAndAllocateTrainer(evidence);
            createPlanAndRenew(evidence);
            recordAndFilterPayment(evidence);
            if (fx(stage::isMaximized)) resize(980, 620);
            double restoredWidth = fx(stage::getWidth);
            close();
            open(fixture);
            assertEquals(Boolean.getBoolean("gymstack.sageTest"),
                    fx(() -> stage.getScene().getStylesheets().contains(GymApp.SAGE_STYLESHEET)));
            assertFalse(fx(stage::isMaximized));
            await(() -> Math.abs(stage.getWidth() - restoredWidth) <= 1);
            assertEquals(restoredWidth, fx(stage::getWidth), 1);
            removeWithConfirmation(evidence);
            switchWorkspace("Switch to demo workspace", "Demo workspace opened.");
            assertEquals("North branch", fx(() -> app.settings().branch()));
            assertFalse(fx(() -> app.settings().renewalBadge()));
            verifyBackupsDialog(evidence);
            verifyV140DesktopFeatures(evidence);
            fx(() -> { root("#workspace-menu", MenuButton.class).getItems().getLast().fire(); return null; });
            captureScene(dialog().getScene(), evidence.resolve("reset-demo-dialog.png"));
            fireDialog();
            awaitNotice("Demo records reset.");
            assertEquals(18, fx(() -> app.service().data().members().size()));
            verifyLiveOperationsLock();
            assertNull(fxError.get());
        } finally {
            fx(() -> {
                for (Window window : java.util.List.copyOf(Window.getWindows())) window.hide();
                if (app != null) app.stop();
                return null;
            });
            Platform.exit();
        }
    }

    private void demoDashboardAndSearch(Path evidence) throws Exception {
        resize(1366, 768);
        await(() -> root("#revenue-chart", Pane.class) != null);
        Thread.sleep(680);
        fx(() -> {
            assertEquals(18, app.service().data().members().size());
            Pane chart = root("#revenue-chart", Pane.class);
            assertEquals(6, chart.lookupAll(".collection-bar").size());
            assertNotNull(chart.lookup(".current-bar"));
            var payments = app.service().data().payments();
            var period = RevenueReport.calculate(Revenue.Period.SIX.range(YearMonth.from(app.service().today())), payments);
            Label selected = root("#revenue-selected-total", Label.class);
            assertEquals("Selected period total, " + Formats.money(period.total()), selected.getAccessibleText());
            if (period.total().compareTo(GymOverview.total(payments)) == 0) {
                assertEquals("Matches all-time", selected.getText());
            }
            return null;
        });
        verifyDashboardAlignment();
        capture(stage, evidence.resolve("dashboard.png"));
        if (screenshotsEnabled()) {
            capturePopup("#workspace-menu", MenuButton.class, MenuButton::show, MenuButton::hide,
                    ".context-menu", evidence.resolve("workspace-menu.png"), false);
            capturePopup("#dashboard-actions", MenuButton.class, MenuButton::show, MenuButton::hide,
                    ".context-menu", evidence.resolve("quick-actions.png"), false);
        }

        verifyNavigationHistory();
        verifyOverviewInteractions(evidence);
        verifyReporting(evidence);
        verifyRenewalQueue(evidence);
        verifySettingsAndCalendar(evidence);

        resize(1920, 1080);
        Thread.sleep(250);
        capture(stage, evidence.resolve("dashboard-wide.png"));

        resize(1366, 768);
        boolean wasExpanded = fx(() -> root(".sidebar", Pane.class).getWidth() >= 100);
        if (wasExpanded) {
            press("#rail-toggle");
            Thread.sleep(280);
        }
        fx(() -> {
            for (Node nav : stage.getScene().getRoot().lookupAll(".nav-button")) {
                assertEquals(bounds(nav).getCenterX(), bounds(nav.lookup(".glyph")).getCenterX(), 1);
            }
            Button settings = root("#workspace-settings", Button.class);
            assertEquals(bounds(settings).getCenterX(), bounds(settings.getGraphic()).getCenterX(), 1);
            return null;
        });
        capture(stage, evidence.resolve("dashboard-rail-collapsed.png"));
        if (wasExpanded) {
            press("#rail-toggle");
            Thread.sleep(280);
        }

        press("#view-expiring");
        Thread.sleep(240);
        fx(() -> {
            assertEquals("Expiring", root("#record-filter", ComboBox.class).getValue());
            assertTrue(root("#records-table", TableView.class).getItems().size() >= 3);
            return null;
        });
        capture(stage, evidence.resolve("memberships.png"));

        press("#plans-tab");
        Thread.sleep(220);
        capture(stage, evidence.resolve("plans.png"));
        press("#terms-tab");

        press("#nav-members");
        Thread.sleep(250);
        capture(stage, evidence.resolve("members.png"));

        // Verify global quick search & clear filter
        fx(() -> {
            TextField global = root("#global-search", TextField.class);
            global.setText("Maya");
            return null;
        });
        Thread.sleep(150);
        fx(() -> {
            root("#global-search", TextField.class).clear();
            TextField search = root("#record-search", TextField.class);
            search.setText("Maya");
            TableView<?> rows = root("#records-table", TableView.class);
            assertEquals(1, rows.getItems().size());
            assertEquals("Maya Dutta", ((Member) rows.getItems().getFirst()).name());
            assertTrue(root("#clear-filter", Button.class).isVisible());
            search.setText("zzzz");
            assertTrue(rows.getItems().isEmpty());
            root("#clear-filter", Button.class).fire();
            assertEquals(18, rows.getItems().size());
            TableColumn<?, ?> header = rows.getColumns().getFirst();
            header.setSortType(TableColumn.SortType.DESCENDING);
            rows.sort();
            assertEquals("Vihaan Ghosh", ((Member) rows.getItems().getFirst()).name());
            return null;
        });

        selectRow(0);
        fx(() -> {
            TableView<?> table = root("#records-table", TableView.class);
            Event.fireEvent(table, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F10, true, false, false, false));
            return null;
        });
        Window context = fx(() -> Window.getWindows().stream().filter(Window::isShowing)
                .filter(w -> w != stage && w.getScene().lookup(".context-menu") != null).findFirst().orElseThrow());
        captureScene(context.getScene(), evidence.resolve("member-context.png"));
        fx(() -> { context.hide(); return null; });

        // Open member details from the selected row.

        clickAction("Details");
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w -> w != stage));
        Thread.sleep(250);
        captureScene(dialog().getScene(), evidence.resolve("member-dialog.png"));
        fx(() -> {
            ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire();
            return null;
        });

        resize(960, 620);
        press("#nav-memberships");
        Thread.sleep(250);
        fx(() -> {
            Node actions = root(".record-actions", Node.class);
            assertTrue(actions.localToScene(actions.getBoundsInLocal()).getMaxX() <= stage.getScene().getWidth() - 16);
            return null;
        });
        capture(stage, evidence.resolve("subscriptions-compact.png"));
        selectRow(0);
        clickAction("Details");
        captureOpenDetail(evidence, "subscription-details.png");
        press("#rail-toggle");
        await(() -> root(".sidebar", Pane.class).getWidth() >= 193);
        fx(() -> {
            Node actions = root(".record-actions", Node.class);
            assertTrue(actions.localToScene(actions.getBoundsInLocal()).getMaxX() <= stage.getScene().getWidth() - 16,
                    "Membership actions must remain visible with the rail expanded on a compact window");
            return null;
        });
        capture(stage, evidence.resolve("subscriptions-compact-expanded.png"));
        press("#rail-toggle");

        resize(1366, 768);
        press("#nav-trainers");
        Thread.sleep(250);
        capture(stage, evidence.resolve("trainers.png"));
        selectRow(0);
        clickAction("Roster");
        captureOpenDetail(evidence, "trainer-details.png");

        press("#nav-payments");
        Thread.sleep(250);
        capture(stage, evidence.resolve("payments.png"));
        selectRow(0);
        clickAction("Details");
        captureOpenDetail(evidence, "receipt-details.png");
    }

    private void verifySharedPageHero() throws Exception {
        for (int[] size : new int[][]{{1280, 800}, {960, 620}}) {
            resize(size[0], size[1]);
            press("#nav-dashboard");
            await(() -> root("#dashboard-hero", PageHero.class) != null
                    && root(".dashboard-scroll", ScrollPane.class).getOpacity() == 1
                    && !root(".dashboard-scroll", ScrollPane.class).isNeedsLayout());
            var expected = fx(() -> bounds(root(".page-hero", PageHero.class)));
            var background = fx(() -> root(".page-hero", PageHero.class).getBackground());
            var titleFont = fx(() -> root(".page-title", Label.class).getFont());
            var subtitleFont = fx(() -> root(".page-subtitle", Label.class).getFont());
            double titleTop = fx(() -> bounds(root(".page-title", Label.class)).getMinY());
            double subtitleTop = fx(() -> bounds(root(".page-subtitle", Label.class)).getMinY());
            var calendarBackground = fx(() -> root("#dashboard-date", Button.class).getBackground());
            var calendar = fx(() -> bounds(root("#dashboard-date", Button.class)));
            var quickActions = fx(() -> bounds(root("#dashboard-actions", MenuButton.class)));
            assertEquals(calendar.getMinY(), quickActions.getMinY(), 1);
            assertTrue(calendar.getMaxX() < quickActions.getMinX());
            for (String page : List.of("members", "trainers", "memberships", "payments", "plans")) {
                press("#nav-" + page);
                await(() -> root("#page-" + page, Pane.class) != null
                        && root("#records-table", TableView.class).getHeight() > 0);
                fx(() -> {
                    PageHero hero = root(".page-hero", PageHero.class);
                    var actual = bounds(hero);
                    assertEquals(expected.getMinX(), actual.getMinX(), 1, page);
                    assertEquals(expected.getMinY(), actual.getMinY(), 1, page);
                    assertEquals(expected.getWidth(), actual.getWidth(), 1, page);
                    assertEquals(expected.getHeight(), actual.getHeight(), 1, page);
                    assertEquals(background, hero.getBackground(), page);
                    assertEquals(titleFont, root(".page-title", Label.class).getFont(), page);
                    assertEquals(subtitleFont, root(".page-subtitle", Label.class).getFont(), page);
                    Pane content = root("#page-" + page, Pane.class);
                    assertEquals(11, bounds(content.getChildren().get(1)).getMinY() - bounds(root(".hero-layout", Pane.class)).getMaxY(), 1, page);
                    assertEquals(titleTop, bounds(root(".page-title", Label.class)).getMinY(), 1, page);
                    assertEquals(subtitleTop, bounds(root(".page-subtitle", Label.class)).getMinY(), 1, page);
                    Button action = root("#page-primary", Button.class);
                    assertEquals(calendarBackground, action.getBackground(), page);
                    var actionBounds = bounds(action);
                    assertEquals(bounds(root(".page-title", Label.class)).getMinX(), actionBounds.getMinX(), 1, page);
                    assertTrue(actionBounds.getMinY() >= bounds(root(".page-subtitle", Label.class)).getMaxY(), page);
                    assertEquals(calendar.getMaxY() <= expected.getMaxY(), actionBounds.getMaxY() <= actual.getMaxY(), page);
                    var records = root("#records-table", TableView.class);
                    for (Node cell : records.lookupAll(".table-cell")) {
                        assertEquals(javafx.geometry.Pos.CENTER, ((javafx.scene.control.TableCell<?, ?>) cell).getAlignment(), page);
                    }
                    var table = bounds(records);
                    assertTrue(table.getHeight() >= 149 && table.getMaxY() < stage.getScene().getHeight(), page);
                    return null;
                });
            }
        }
        resize(1366, 768);
    }

    private void verifyDashboardAlignment() throws Exception {
        fx(() -> {
            assertEquals("Your gym at a glance.", root(".page-subtitle", Label.class).getText());
            var activity = root("#dashboard-activity", Pane.class);
            assertEquals(4, activity.lookupAll(".activity-description").size());
            for (Node line : activity.lookupAll(".activity-description")) {
                Label description = (Label) line;
                assertTrue(description.getText().contains(" — "));
                assertFalse(description.isWrapText());
            }
            var times = activity.lookupAll(".time-label").stream().map(DesktopSmokeTest::bounds).toList();
            for (Bounds time : times) assertEquals(times.getFirst().getMaxX(), time.getMaxX(), 1);

            var metrics = root("#dashboard-metrics", Pane.class);
            for (String selector : List.of(".metric-label", ".metric-value", ".summary-note")) {
                var lines = metrics.lookupAll(selector).stream().map(DesktopSmokeTest::bounds).toList();
                assertEquals(3, lines.size());
                for (Bounds line : lines) assertEquals(lines.getFirst().getCenterY(), line.getCenterY(), 1);
            }

            GymData data = app.service().data();
            GymOverview overview = new GymOverview(data, app.service().today());
            for (Membership.Status status : List.of(Membership.Status.ACTIVE, Membership.Status.EXPIRING,
                    Membership.Status.EXPIRED, Membership.Status.UPCOMING, Membership.Status.NONE)) {
                Button filter = root("#membership-status-" + status.name().toLowerCase(Locale.ROOT), Button.class);
                long count = overview.count(status);
                assertEquals(Long.toString(count), ((Label) filter.lookup(".status-count")).getText().strip());
                assertEquals(Math.round(100.0 * count / data.members().size()) + "%",
                        ((Label) filter.lookup(".status-percent")).getText().strip());
            }
            for (String selector : List.of(".status-count", ".status-percent")) {
                var numbers = stage.getScene().getRoot().lookupAll(selector).stream().map(DesktopSmokeTest::bounds).toList();
                assertEquals(5, numbers.size());
                for (Bounds numeric : numbers) assertEquals(numbers.getFirst().getMaxX(), numeric.getMaxX(), 1);
            }
            var search = bounds(root("#global-search", TextField.class));
            var slot = bounds(root("#global-search-slot", Pane.class));
            assertEquals(slot.getCenterX(), search.getCenterX(), 1);
            assertTrue(search.getWidth() <= 501);
            double iconX = bounds(root("#nav-dashboard", ToggleButton.class).getGraphic()).getCenterX();
            for (Node nav : stage.getScene().getRoot().lookupAll(".nav-button")) {
                assertEquals(iconX, bounds(((ToggleButton) nav).getGraphic()).getCenterX(), 1);
            }
            return null;
        });
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private <T> void capturePopup(String id, Class<T> type, java.util.function.Consumer<T> show,
                                  java.util.function.Consumer<T> hide, String selector, Path file, boolean inDialog) throws Exception {
        T control = fx(() -> type.cast(inDialog ? dialog().lookup(id) : stage.getScene().lookup(id)));
        fx(() -> { show.accept(control); return null; });
        await(() -> popupScene(selector) != null);
        captureScene(fx(() -> popupScene(selector)), file);
        fx(() -> { hide.accept(control); return null; });
    }

    private Scene popupScene(String selector) {
        return Window.getWindows().stream().filter(Window::isShowing)
                .map(Window::getScene).filter(scene -> scene != null && scene.lookup(selector) != null)
                .findFirst().orElse(null);
    }

    private void captureOpenDetail(Path evidence, String name) throws Exception {
        await(() -> dialog().isVisible()
                && dialog().lookup(".dialog-scroll") instanceof ScrollPane s
                && !s.isNeedsLayout()
                && s.getViewportBounds().getHeight() > 80);
        captureScene(dialog().getScene(), evidence.resolve(name));
        fx(() -> {
            var scroll = (ScrollPane) dialog().lookup(".dialog-scroll");
            assertFalse(scroll.lookup(".viewport").isCache());
            assertTrue(scroll.getViewportBounds().getHeight() >= scroll.getContent().getLayoutBounds().getHeight() - 2,
                    () -> "Ordinary detail body clips at " + scroll.getViewportBounds());
            ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire();
            return null;
        });
    }

    private void verifyNavigationHistory() throws Exception {
        resize(960, 680);
        await(() -> bounds(root("#renewal-queue", Pane.class)).getMinY()
                > bounds(root("#dashboard-revenue-chart", Pane.class)).getMaxY());
        fx(() -> {
            ScrollPane overview = root(".dashboard-scroll", ScrollPane.class);
            overview.setVvalue(1);
            return null;
        });
        await(() -> {
            ScrollPane overview = root(".dashboard-scroll", ScrollPane.class);
            var activity = bounds(root("#dashboard-activity", Pane.class));
            var viewport = bounds(overview.lookup(".viewport"));
            return activity.getMaxY() <= viewport.getMaxY() + 1;
        });
        fx(() -> {
            root(".dashboard-scroll", ScrollPane.class).setVvalue(0);
            return null;
        });
        resize(1280, 800);
        await(() -> root("#dashboard-activity", Pane.class).getBoundsInParent().getHeight() > 0
                && !root(".dashboard-scroll", ScrollPane.class).isNeedsLayout());
        fx(() -> {
            var hero = bounds(root("#dashboard-hero", Pane.class));
            var primary = bounds(root("#dashboard-primary", Pane.class));
            var metrics = bounds(root("#dashboard-metrics", Pane.class));
            var analytics = bounds(root("#dashboard-revenue-chart", Pane.class));
            var queue = bounds(root("#renewal-queue", Pane.class));
            var activity = bounds(root("#dashboard-activity", Pane.class));
            if (stage.getWidth() >= 1200) {
                assertEquals(11, metrics.getMinY() - bounds(root(".hero-layout", Pane.class)).getMaxY(), 1);
                assertEquals(11, analytics.getMinY() - metrics.getMaxY(), 1);
                assertEquals(metrics.getMinY(), queue.getMinY(), 1);
                assertEquals(analytics.getMaxY(), queue.getMaxY(), 1);
                assertEquals(12, queue.getMinX() - analytics.getMaxX(), 1);
                assertEquals(11, activity.getMinY() - queue.getMaxY(), 1);
                assertEquals(hero.getMinX(), activity.getMinX(), 1);
                assertEquals(primary.getWidth(), activity.getWidth(), 1);
                assertEquals(hero.getWidth(), activity.getWidth(), 1);
                assertEquals(metrics.getWidth(), analytics.getWidth(), 1);
                assertEquals(metrics.getMinX(), analytics.getMinX(), 1);
                assertEquals(analytics.getMinX(), hero.getMinX(), 1);
            }
            ScrollPane overview = root(".dashboard-scroll", ScrollPane.class);
            if (stage.getHeight() >= 798) {
                assertTrue(overview.getContent().getBoundsInLocal().getHeight() <= overview.getViewportBounds().getHeight() + 2,
                        () -> "Dashboard height " + overview.getContent().getLayoutBounds().getHeight()
                                + " exceeds the laptop viewport " + overview.getViewportBounds().getHeight());
            }
            assertEquals(Long.toString(app.service().data().memberships().size()),
                    ((Label) root("#membership-summary", Button.class).lookup(".metric-value")).getText());
            for (Node node : stage.getScene().getRoot().lookupAll(".dashboard-list-row .button")) {
                Button button = (Button) node;
                if (!button.getText().isEmpty()) assertTrue(button.getWidth() >= button.prefWidth(-1) - 1,
                        "Renewal actions must show their complete labels");
            }
            return null;
        });
        resize(1366, 768);
        assertTrue(fx(() -> root("#history-back", Button.class).isDisabled()));
        fx(() -> {
            MenuButton actions = root("#dashboard-actions", MenuButton.class);
            assertEquals(3, actions.getItems().size());
            actions.getItems().getFirst().fire();
            return null;
        });
        await(() -> dialog().isVisible());
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CANCEL)).fire(); return null; });
        press("#membership-summary");
        await(() -> root("#record-filter", ComboBox.class) != null);
        assertEquals("All statuses", fx(() -> root("#record-filter", ComboBox.class).getValue()));
        press("#history-back");
        await(() -> root("#membership-status-none", Button.class) != null);
        press("#membership-status-none");
        await(() -> root("#record-filter", ComboBox.class) != null);
        assertEquals("No membership", fx(() -> root("#record-filter", ComboBox.class).getValue()));
        press("#history-back");
        press("#nav-members");
        fx(() -> {
            ComboBox<?> filter = root("#record-filter", ComboBox.class);
            filter.getSelectionModel().select(filter.getItems().indexOf("All statuses"));
            root("#record-search", TextField.class).setText("Maya");
            root("#records-table", TableView.class).getSelectionModel().selectFirst();
            return null;
        });
        press("#nav-plans");
        historyShortcut(KeyCode.LEFT);
        assertEquals("Maya", fx(() -> root("#record-search", TextField.class).getText()));
        assertNotNull(fx(() -> root("#records-table", TableView.class).getSelectionModel().getSelectedItem()));
        historyShortcut(KeyCode.RIGHT);
        assertTrue(fx(() -> root("#plans-tab", ToggleButton.class).isSelected()));
        press("#history-back");
        fx(() -> { root("#record-search", TextField.class).clear(); return null; });
        press("#nav-dashboard");
        assertTrue(fx(() -> root("#history-forward", Button.class).isDisabled()));
    }

    private void historyShortcut(KeyCode direction) throws Exception {
        fx(() -> {
            stage.getScene().getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", direction, false, false, true, false));
            return null;
        });
    }

    private void verifyOverviewInteractions(Path evidence) throws Exception {
        // Returning to Overview mounts a new scroll pane. Wait for its first styled layout.
        await(() -> root(".dashboard-scroll", ScrollPane.class).getOpacity() == 1
                && root(".dashboard-page", Pane.class).getBoundsInLocal().getHeight() > 0
                && root(".dashboard-scroll", ScrollPane.class).getViewportBounds().getHeight() > 0
                && !root(".dashboard-scroll", ScrollPane.class).isNeedsLayout());
        fx(() -> {
            Label heading = root(".page-title", Label.class);
            assertEquals("Inter SemiBold", heading.getFont().getName());
            assertEquals("Inter SemiBold", root(".metric-label", Label.class).getFont().getName());
            assertEquals("Inter Medium", root(".overview-date", Label.class).getFont().getName());
            for (Node parent = heading; parent != null; parent = parent.getParent()) {
                assertFalse(parent.isCache(), "Dashboard text should render at the active output scale");
                assertNull(parent.getEffect());
                assertEquals(1.0, parent.getOpacity());
            }
            ScrollPane dashboard = root(".dashboard-scroll", ScrollPane.class);
            var hero = bounds(root(".page-hero", Pane.class));
            double actionStrip = bounds(root(".hero-layout", Pane.class)).getMaxY() - hero.getMaxY();
            if (stage.getWidth() >= 1200 && stage.getHeight() >= 768) {
                assertTrue(bounds(root("#dashboard-date", Button.class)).getMaxY() <= dashboard.getViewportBounds().getHeight());
                assertTrue(dashboard.getContent().getBoundsInLocal().getHeight() <= dashboard.getViewportBounds().getHeight() + actionStrip + 2,
                        () -> "Laptop dashboard content " + dashboard.getContent().getBoundsInLocal().getHeight()
                                + " exceeds viewport " + dashboard.getViewportBounds().getHeight());
            }
            System.out.printf("Native rendering: output %.2fx%.2f, render %.2fx%.2f, heading %s, body %s%n",
                    stage.getOutputScaleX(), stage.getOutputScaleY(), stage.getRenderScaleX(), stage.getRenderScaleY(),
                    heading.getFont().getName(), root(".overview-date", Label.class).getFont().getName());
            return null;
        });
        press("#alerts-button");
        Window popup = fx(() -> Window.getWindows().stream().filter(Window::isShowing)
                .filter(w -> w != stage && w.getScene().lookup(".popover-card") != null).findFirst().orElseThrow());
        captureScene(popup.getScene(), evidence.resolve("renewal-alerts.png"));
        fx(() -> {
            Button renew = popup.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                    .filter(b -> "Renew".equals(b.getText())).findFirst().orElseThrow();
            renew.fire();
            return null;
        });
        await(() -> dialog().isVisible());
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CANCEL)).fire(); return null; });
        press("#view-unpaid");
        fx(() -> {
            assertEquals("Balance due", root("#record-filter", ComboBox.class).getValue());
            GymOverview overview = new GymOverview(app.service().data(), app.service().today());
            TableView<?> rows = root("#records-table", TableView.class);
            assertFalse(rows.getItems().isEmpty());
            for (Object item : rows.getItems()) assertNull(overview.payment(((Membership) item).id()));
            return null;
        });
        press("#nav-dashboard");
        fx(() -> {
            TextField field = root("#global-search", TextField.class);
            field.setText("a");
            return null;
        });
        Window searchWindow = fx(() -> Window.getWindows().stream().filter(Window::isShowing)
                .filter(w -> w != stage && w.getScene().lookup(".popover-card") != null).findFirst().orElseThrow());
        captureScene(searchWindow.getScene(), evidence.resolve("global-search.png"));
        if (screenshotsEnabled()) {
            fx(() -> { root("#global-search", TextField.class).setText("zz-no-matches"); return null; });
            captureScene(searchWindow.getScene(), evidence.resolve("global-search-empty.png"));
            fx(() -> { root("#global-search", TextField.class).setText("a"); return null; });
        }
        fx(() -> {
            searchWindow.hide();
            TextField field = root("#global-search", TextField.class);
            boolean mac = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
            Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.K, false, !mac, false, mac));
            assertTrue(searchWindow.isShowing(), "Shortcut+K should reopen the current query");
            field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
            field.fireEvent(new javafx.event.ActionEvent());
            return null;
        });
        await(() -> dialog().isVisible());
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire(); return null; });
        press("#rail-toggle");
        Thread.sleep(45);
        press("#rail-toggle");
        for (String section : java.util.List.of("members", "trainers", "memberships", "payments", "dashboard")) {
            press("#nav-" + section);
        }
        double expectedRail = fx(() -> stage.getWidth() < 1100 ? 66 : 194);
        await(() -> Math.abs(root(".sidebar", Pane.class).getWidth() - expectedRail) < 1
                && root("#revenue-chart", Pane.class) != null);
    }

    private void verifyReporting(Path evidence) throws Exception {
        selectRevenuePeriod(Revenue.Period.THREE);
        await(() -> stage.getScene().getRoot().lookupAll(".collection-bar").size() == 3);
        selectRevenuePeriod(Revenue.Period.TWELVE);
        await(() -> stage.getScene().getRoot().lookupAll(".collection-bar").size() == 12);
        capture(stage, evidence.resolve("revenue-twelve.png"));
        selectRevenuePeriod(Revenue.Period.ALL);
        assertFalse(fx(() -> root("#revenue-selected-total", Label.class).getParent().isVisible()));
        int monthsWithPayments = fx(() -> (int) app.service().data().payments().stream()
                .map(payment -> java.time.YearMonth.from(payment.paidOn())).distinct().count());
        await(() -> stage.getScene().getRoot().lookupAll(".collection-bar").size() == monthsWithPayments);

        press("#expand-revenue");
        await(() -> dialog().lookup(".analysis-chart") != null);
        captureScene(dialog().getScene(), evidence.resolve("revenue-expanded.png"));
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire(); return null; });
        await(() -> Window.getWindows().stream().filter(Window::isShowing).noneMatch(w -> w != stage));

        selectRevenuePeriod(Revenue.Period.THREE);
        YearMonth now = fx(() -> YearMonth.from(app.service().today()));
        String currentMonth = now.toString();
        String monthId = "#month-" + currentMonth;
        fx(() -> {
            stage.toFront();
            stage.requestFocus();
            var payments = app.service().data().payments();
            var report = RevenueReport.calculate(Revenue.Period.THREE.range(now), payments);
            assertEquals(Formats.money(report.total()), root("#revenue-selected-total", Label.class).getText());
            assertEquals(Formats.money(GymOverview.total(payments)), root("#revenue-all-time", Label.class).getText());
            var month = report.months().getLast();
            assertTrue(root(monthId, Button.class).getAccessibleText().contains(
                    Formats.money(month.total()) + " · " + month.payments().size() + " payment"));
            root(monthId, Button.class).requestFocus();
            return null;
        });
        await(() -> !stage.isFocused()
                ? stage.getScene().getFocusOwner() == root(monthId, Button.class)
                : root(".chart-callout", Label.class).isVisible());
        if (fx(stage::isFocused)) {
            capture(stage, evidence.resolve("revenue-focused.png"));
        }
        press(monthId);
        await(() -> dialog().lookup("#records-table") != null);
        captureScene(dialog().getScene(), evidence.resolve("revenue-month.png"));
        fx(() -> {
            Button openPayments = dialog().lookupAll(".button").stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).filter(button -> button.getText().equals("Open Payments")).findFirst().orElseThrow();
            openPayments.fire();
            return null;
        });
        await(() -> root("#clear-payment-period", Button.class) != null);
        assertTrue(fx(() -> root("#records-table", TableView.class).getItems().stream()
                .allMatch(item -> java.time.YearMonth.from(((Payment) item).paidOn()).toString().equals(currentMonth))));
        capture(stage, evidence.resolve("payments-month.png"));
        historyShortcut(KeyCode.LEFT);
        await(() -> root("#revenue-period", ComboBox.class) != null);
        assertEquals(Revenue.Period.THREE, fx(() -> root("#revenue-period", ComboBox.class).getValue()));
        historyShortcut(KeyCode.RIGHT);
        await(() -> root("#clear-payment-period", Button.class) != null);
        historyShortcut(KeyCode.LEFT);
        await(() -> root("#revenue-period", ComboBox.class) != null);
        selectRevenuePeriod(Revenue.Period.SIX);

        press("#activity-history");
        await(() -> dialog().lookup("#records-table") != null);
        captureScene(dialog().getScene(), evidence.resolve("activity-history.png"));
        fx(() -> {
            TableView<?> history = (TableView<?>) dialog().lookup("#records-table");
            assertEquals(app.service().data().activity().size(), history.getItems().size());
            history.getSelectionModel().selectFirst();
            history.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            return null;
        });
        await(() -> dialog().lookup(".detail-line") != null);
        captureScene(dialog().getScene(), evidence.resolve("activity-linked-record.png"));
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire(); return null; });
    }

    private void verifyRenewalQueue(Path evidence) throws Exception {
        GymData original = fx(() -> app.service().data());
        var view = new GymOverview(original, fx(() -> app.service().today()));
        var eligible = view.expiring();
        assertEquals(5, eligible.size(), "Fresh Demo records should cover five realistic upcoming renewals");
        fx(() -> { assertRenewalLayout(5); return null; });
        capture(stage, evidence.resolve("renewal-layout-5.png"));
        press("#queue-renew-4");
        await(() -> dialog().isVisible());
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CANCEL)).fire(); return null; });

        try {
            int unpaidRow = java.util.stream.IntStream.range(0, eligible.size())
                    .filter(index -> view.payment(eligible.get(index).id()) == null).findFirst().orElseThrow();
            press("#queue-pay-" + unpaidRow);
            choose("#payment-method", Payment.Method.UPI.ordinal());
            fireDialog();
            awaitNotice("Payment recorded.");
            fx(() -> {
                assertNull(root("#queue-pay-" + unpaidRow, Button.class));
                assertEquals("Paid", root("#queue-paid-" + unpaidRow, Label.class).getText());
                assertRenewalLayout(5);
                return null;
            });
            for (int count : List.of(4, 3, 1, 0)) {
                var removed = eligible.stream().skip(count).map(Membership::id).collect(Collectors.toSet());
                GymData sparse = new GymData(original.members(), original.trainers(), original.plans(),
                        original.memberships().stream().filter(term -> !removed.contains(term.id())).toList(),
                        original.payments().stream().filter(payment -> !removed.contains(payment.membershipId())).toList(),
                        original.activity());
                fx(() -> { app.service().reset(sparse); return null; });
                press("#nav-members");
                press("#nav-dashboard");
                await(() -> root(".renewal-footer", Pane.class) != null && root(".renewal-footer", Pane.class).getWidth() > 0);
                fx(() -> { assertRenewalLayout(count); return null; });
                capture(stage, evidence.resolve("renewal-layout-" + count + ".png"));
            }
        } finally {
            fx(() -> { app.service().reset(original); return null; });
            press("#nav-members");
            press("#nav-dashboard");
        }
    }

    private void assertRenewalLayout(int count) {
        Pane queue = root("#renewal-queue", Pane.class);
        assertEquals(count, queue.lookupAll(".dashboard-list-row").size());
        for (String selector : List.of(".queue-payment", ".renewal-days", ".queue-renew")) {
            var columns = queue.lookupAll(selector).stream().map(DesktopSmokeTest::bounds).toList();
            assertEquals(count, columns.size());
            for (Bounds column : columns) {
                assertEquals(columns.getFirst().getMinX(), column.getMinX(), .01);
                assertEquals(columns.getFirst().getWidth(), column.getWidth(), .01);
            }
        }
        assertEquals(5 - count, queue.lookupAll(".renewal-outlook-row").size());
        assertEquals(count + (count == 1 ? " renewal pending" : " renewals pending"),
                root(".renewal-pending", Label.class).getText());
        GymData data = app.service().data();
        var today = app.service().today();
        var view = new GymOverview(data, today);
        var eligible = view.expiring();
        String next = eligible.isEmpty() ? "—" : eligible.getFirst().end().equals(today) ? "Today"
                : eligible.getFirst().end().format(Formats.SHORT_DATE);
        assertEquals("Next due: " + next, root(".renewal-next", Label.class).getText());
        if (count < 5) {
            var cutoff = today.plusDays(Membership.EXPIRY_WINDOW_DAYS);
            var firstLater = data.members().stream().map(member -> view.displayMembership(member.id()))
                    .filter(java.util.Objects::nonNull).map(Membership::end).filter(end -> end.isAfter(cutoff))
                    .min(Comparator.naturalOrder()).map(Formats.SHORT_DATE::format).orElse("None scheduled");
            assertTrue(queue.lookupAll(".renewal-outlook-row .item-title").stream().map(Label.class::cast)
                    .anyMatch(label -> label.getText().equals(firstLater)));
        }
        if (stage.getWidth() >= 1200) {
            assertEquals(bounds(root("#dashboard-revenue-chart", Pane.class)).getMaxY(), bounds(queue).getMaxY(), .01);
        }
        Bounds footer = bounds(root(".renewal-footer", Pane.class));
        double lastRow = queue.lookupAll(count == 5 ? ".dashboard-list-row" : ".renewal-outlook-row")
                .stream().map(DesktopSmokeTest::bounds)
                .mapToDouble(Bounds::getMaxY).max().orElseThrow();
        assertEquals(4, footer.getMinY() - lastRow, 2);
        assertEquals(9, bounds(queue).getMaxY() - footer.getMaxY(), 2);
    }

    private void verifySettingsAndCalendar(Path evidence) throws Exception {
        press("#workspace-settings");
        await(() -> dialog().lookup("#settings-gym-name") != null);
        captureScene(dialog().getScene(), evidence.resolve("workspace-settings.png"));
        fill("#settings-opens", "29:00");
        fireDialog();
        await(() -> error().contains("24-hour format"));
        fill("#settings-branch", "North branch");
        fill("#settings-location", "Training district");
        fill("#settings-opens", "05:30");
        fill("#settings-closes", "21:00");
        fx(() -> {
            var payment = (ComboBox<?>) dialog().lookup("#settings-payment-method");
            payment.getSelectionModel().select(payment.getItems().indexOf("UPI"));
            ((CheckBox) dialog().lookup("#settings-renewal-badge")).setSelected(false);
            return null;
        });
        fireDialog();
        awaitNotice("Workspace settings saved.");
        fx(() -> {
            assertFalse(root(".alerts-count", Label.class).isVisible());
            assertEquals(Payment.Method.UPI, app.settings().paymentMethod());
            return null;
        });
        await(() -> root("#renewal-queue", Pane.class) != null
                && root("#renewal-queue", Pane.class).lookup(".mini-warning") != null);
        String pay = fx(() -> root("#renewal-queue", Pane.class).lookup(".mini-warning").getId());
        press("#" + pay);
        await(() -> dialog().lookup("#payment-method") != null);
        fx(() -> {
            assertEquals(Payment.Method.UPI, ((ComboBox<?>) dialog().lookup("#payment-method")).getValue());
            ((Button) dialog().lookupButton(ButtonType.CANCEL)).fire();
            return null;
        });

        press("#dashboard-date");
        await(() -> dialog().lookup("#schedule-date") != null);
        var due = fx(() -> new GymOverview(app.service().data(), app.service().today()).expiring().getFirst());
        fx(() -> {
            DatePicker picker = (DatePicker) dialog().lookup("#schedule-date");
            assertEquals(app.service().today(), picker.getValue());
            ((Button) dialog().lookup("#schedule-next-day")).fire();
            assertEquals(app.service().today().plusDays(1), picker.getValue());
            picker.setValue(due.end());
            Pane results = (Pane) dialog().lookup("#schedule-results");
            var values = results.lookupAll(".detail-value").stream().map(Label.class::cast).map(Label::getText).toList();
            assertTrue(values.contains(app.settings().hours(due.end().getDayOfWeek())));
            assertTrue(results.lookupAll(".text-button").stream().map(Button.class::cast)
                    .anyMatch(button -> button.getText().contains(due.memberName())));
            return null;
        });
        captureScene(dialog().getScene(), evidence.resolve("daily-schedule.png"));
        if (screenshotsEnabled()) {
            capturePopup("#schedule-date", DatePicker.class, DatePicker::show, DatePicker::hide,
                    ".date-picker-popup", evidence.resolve("schedule-calendar.png"), true);
        }
        fx(() -> {
            Button open = dialog().lookupAll(".text-button").stream().map(Button.class::cast)
                    .filter(button -> button.getText().contains(due.memberName())).findFirst().orElseThrow();
            open.fire();
            return null;
        });
        await(() -> dialog().lookup(".detail-line") != null);
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire(); return null; });
    }

    private void selectRevenuePeriod(Revenue.Period period) throws Exception {
        fx(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<Revenue.Period> selector = (ComboBox<Revenue.Period>) root("#revenue-period", ComboBox.class);
            selector.setValue(period);
            return null;
        });
    }

    private void registerAndEdit(Path evidence) throws Exception {
        press("#nav-members");
        assertTrue(fx(() -> root("#records-table", TableView.class).getItems().isEmpty()));
        capture(stage, evidence.resolve("members-empty.png"));
        if (screenshotsEnabled()) {
            for (String page : java.util.List.of("trainers", "memberships", "plans", "payments")) {
                press("#nav-" + page);
                capture(stage, evidence.resolve(page + "-empty.png"));
            }
            press("#nav-dashboard");
            capture(stage, evidence.resolve("dashboard-empty.png"));
            press("#nav-members");
        }
        press("#page-primary");
        await(() -> hasNodeFocus(dialog().getScene(), dialog().lookup("#member-name")));
        captureScene(dialog().getScene(), evidence.resolve("member-form.png"));
        fx(() -> {
            Event.fireEvent(dialog().lookup("#member-name"),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            return null;
        });
        await(() -> hasNodeFocus(dialog().getScene(), dialog().lookup("#member-phone")));
        fill("#member-name", "Mina Example");
        fill("#member-phone", "bad number");
        fireDialog();
        await(() -> "Enter 7 to 15 digits, including the country code after + for international numbers.".equals(error()));
        assertEquals(0, fx(() -> app.service().data().members().size()));
        await(() -> hasNodeFocus(dialog().getScene(), dialog().lookup("#form-error")));
        captureScene(dialog().getScene(), evidence.resolve("member-validation.png"));
        fill("#member-phone", "0000000400");
        fill("#member-email", "mina@example.invalid");
        fireDialog();
        awaitNotice("Member registered.");
        var id = fx(() -> app.service().data().members().getFirst().id());

        selectRow(0);
        clickAction("Edit");
        captureScene(dialog().getScene(), evidence.resolve("member-edit.png"));
        fill("#member-name", "Mina Edited");
        fireDialog();
        awaitNotice("Member updated.");
        assertEquals(id, fx(() -> app.service().data().members().getFirst().id()));
        assertEquals("Mina Edited", fx(() -> app.service().data().members().getFirst().name()));
    }

    private void addAndAllocateTrainer(Path evidence) throws Exception {
        press("#nav-trainers");
        press("#page-primary");
        captureScene(dialog().getScene(), evidence.resolve("trainer-form.png"));
        fill("#trainer-name", "Nila Example");
        fill("#trainer-phone", "0000000500");
        fill("#trainer-specialty", "Mobility");
        fill("#trainer-capacity", "2");
        fireDialog();
        awaitNotice("Trainer added.");
        selectRow(0);
        clickAction("Edit");
        captureScene(dialog().getScene(), evidence.resolve("trainer-edit.png"));
        fill("#trainer-capacity", "1");
        fireDialog();
        awaitNotice("Trainer updated.");
        selectRow(0);
        clickAction("Allocate");
        captureScene(dialog().getScene(), evidence.resolve("allocation-form.png"));
        choose("#allocation-member", 0);
        fireDialog();
        awaitNotice("Trainer allocation saved.");
        press("#nav-members");
        selectRow(0);
        clickAction("Allocate");
        captureScene(dialog().getScene(), evidence.resolve("allocate-trainer.png"));
        fx(() -> { ((Button) dialog().lookup("#dialog-cancel")).fire(); return null; });
        fx(() -> {
            GymData data = app.service().data();
            assertEquals(data.trainers().getFirst().id(), data.members().getFirst().trainerId());
            return null;
        });
    }

    private void createPlanAndRenew(Path evidence) throws Exception {
        press("#nav-memberships");
        press("#plans-tab");
        press("#page-primary");
        fill("#plan-name", "Studio Pass");
        fill("#plan-fee", "1249.50");
        captureScene(dialog().getScene(), evidence.resolve("plan-form.png"));
        fireDialog();
        awaitNotice("Plan created.");
        selectRow(0);
        clickAction("Edit plan");
        captureScene(dialog().getScene(), evidence.resolve("plan-edit.png"));
        fx(() -> { ((Button) dialog().lookup("#dialog-cancel")).fire(); return null; });
        press("#terms-tab");
        press("#page-primary");
        choose("#subscription-member", 0);
        choose("#subscription-plan", 0);
        captureScene(dialog().getScene(), evidence.resolve("subscription-form.png"));
        if (screenshotsEnabled()) {
            capturePopup("#subscription-start", DatePicker.class, DatePicker::show, DatePicker::hide,
                    ".date-picker-popup", evidence.resolve("calendar.png"), true);
        }
        fx(() -> {
            DatePicker start = (DatePicker) dialog().lookup("#subscription-start");
            start.getEditor().requestFocus();
            start.getEditor().setText("31 Feb 2026");
            dialog().lookup("#dialog-submit").requestFocus();
            return null;
        });
        fireDialog();
        await(() -> error().startsWith("Enter a date"));
        fx(() -> {
            DatePicker start = (DatePicker) dialog().lookup("#subscription-start");
            start.getEditor().setText(app.service().today().toString());
            return null;
        });
        fireDialog();
        awaitNotice("Subscription started.");

        selectRow(0);
        clickAction("Renew");
        captureScene(dialog().getScene(), evidence.resolve("renewal-form.png"));
        fireDialog();
        awaitNotice("Subscription renewed.");
        fx(() -> {
            var terms = app.service().data().memberships().stream().sorted(Comparator.comparing(Membership::start)).toList();
            assertEquals(2, terms.size());
            assertEquals(terms.getFirst().end().plusDays(1), terms.getLast().start());
            assertEquals(new BigDecimal("1249.50"), terms.getLast().fee());
            return null;
        });
    }

    private void recordAndFilterPayment(Path evidence) throws Exception {
        press("#nav-payments");
        press("#page-primary");
        choose("#payment-membership", 0);
        choose("#payment-method", Payment.Method.UPI.ordinal());
        fill("#payment-amount", "249.50");
        captureScene(dialog().getScene(), evidence.resolve("payment-form.png"));
        fireDialog();
        awaitNotice("Payment recorded.");
        fx(() -> {
            var data = app.service().data();
            var paidTerm = data.memberships().stream()
                    .filter(term -> term.id().equals(data.payments().getFirst().membershipId())).findFirst().orElseThrow();
            assertEquals("Part paid", new GymOverview(data, app.service().today()).paymentStatus(paidTerm));
            assertEquals(new BigDecimal("249.50"), data.payments().getFirst().amount());
            return null;
        });
        press("#page-primary");
        choose("#payment-membership", 0);
        choose("#payment-method", Payment.Method.CASH.ordinal());
        fireDialog();
        await(() -> app.service().data().payments().size() == 2);
        awaitNotice("Payment recorded.");
        fx(() -> {
            assertEquals(new BigDecimal("1249.50"), new GymOverview(app.service().data(), app.service().today()).revenue());
            ComboBox<?> method = root("#record-filter", ComboBox.class);
            method.getSelectionModel().select(1);
            assertEquals(1, root("#records-table", TableView.class).getItems().size());
            method.getSelectionModel().select(2);
            assertEquals(1, root("#records-table", TableView.class).getItems().size());
            return null;
        });
        press("#nav-dashboard");
        await(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            return stage.getScene().lookup("#revenue-all-time") instanceof Label amount
                    && "₹1,249.50".equals(amount.getText());
        });
    }

    private void removeWithConfirmation(Path evidence) throws Exception {
        assertFalse(fx(() -> app.demo()));
        fx(() -> {
            var data = app.service().data();
            assertEquals("Mina Edited", data.members().getFirst().name());
            assertEquals(data.trainers().getFirst().id(), data.members().getFirst().trainerId());
            assertEquals(2, data.memberships().size());
            assertEquals(2, data.payments().size());
            return null;
        });
        press("#nav-trainers");
        selectRow(0);
        clickAction("Remove");
        await(() -> hasNodeFocus(dialog().getScene(), dialog().lookup("#dialog-cancel")));
        captureScene(dialog().getScene(), evidence.resolve("remove-confirmation.png"));
        fx(() -> { ((Button) dialog().lookup("#dialog-cancel")).fire(); return null; });
        assertEquals(1, fx(() -> app.service().data().trainers().size()));
        clickAction("Remove");
        fireDialog();
        awaitNotice("Trainer removed.");
        press("#nav-dashboard");
        await(() -> root("#activity-entry-0", Button.class) != null);
        press("#activity-entry-0");
        await(() -> dialog().lookupAll(".dialog-title").stream().filter(Label.class::isInstance)
                .map(Label.class::cast).anyMatch(label -> label.getText().equals("Record unavailable")));
        captureScene(dialog().getScene(), evidence.resolve("activity-record-unavailable.png"));
        fx(() -> { ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire(); return null; });
        assertNull(fx(() -> app.service().data().members().getFirst().trainerId()));

        press("#nav-members");
        selectRow(0);
        clickAction("Remove");
        fireDialog();
        awaitNotice("Member removed.");
        assertTrue(fx(() -> app.service().data().members().isEmpty()));
        assertEquals(2, fx(() -> app.service().data().payments().size()));
    }

    private void open(Path directory) throws Exception {
        fx(() -> {
            app = new GymApp();
            stage = new Stage();
            app.start(stage, directory);
            stage.toFront();
            return null;
        });
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w ->
                w != stage && w.getScene() != null && w.getScene().lookup("#workspace-key-primary") != null)
                || (root("#save-notice", Label.class) != null
                    && "Ready".equals(root("#save-notice", Label.class).getText())));
        completeWorkspaceKeyIfShown("SmokeTestPassphrase!2026");
        awaitNotice("Ready");
    }

    private void close() throws Exception {
        fx(() -> {
            stage.close();
            app.stop();
            app = null;
            return null;
        });
    }

    private void switchWorkspace(String menuItem, String message) throws Exception {
        fx(() -> {
            root("#workspace-menu", MenuButton.class).getItems().stream()
                    .filter(item -> menuItem.equals(item.getText())).findFirst().orElseThrow().fire();
            return null;
        });
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w ->
                w != stage && w.getScene() != null && w.getScene().lookup("#workspace-key-primary") != null)
                || (root("#save-notice", Label.class) != null
                    && message.equals(root("#save-notice", Label.class).getText())));
        completeWorkspaceKeyIfShown("SmokeTestPassphrase!2026");
        awaitNotice(message);
        dismissGeneratedRecoveryKeyIfShown();
    }

    private void completeWorkspaceKeyIfShown(String passphrase) throws Exception {
        while (true) {
            boolean handled = fx(() -> {
                for (Window w : Window.getWindows()) {
                    if (w != stage && w.isShowing() && w.getScene() != null
                            && w.getScene().lookup("#workspace-key-primary") instanceof TextField primary) {
                        DialogPane pane = (DialogPane) w.getScene().getRoot();
                        primary.setText(passphrase);
                        if (w.getScene().lookup("#workspace-key-confirm") instanceof TextField confirm
                                && confirm.isVisible() && confirm.isManaged()) {
                            confirm.setText(passphrase);
                        }
                        ((Button) pane.lookupButton(ButtonType.OK)).fire();
                        return true;
                    }
                }
                return false;
            });
            if (!handled) break;
            Thread.sleep(200);
            dismissGeneratedRecoveryKeyIfShown();
        }
    }

    private void dismissGeneratedRecoveryKeyIfShown() throws Exception {
        Thread.sleep(150);
        fx(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w != stage && w.isShowing() && w.getScene() != null
                        && w.getScene().lookup("#recovery-key-display") instanceof TextField display) {
                    assertFalse(display.getText().isBlank(), "Generated Recovery Key must be displayed");
                    DialogPane pane = (DialogPane) w.getScene().getRoot();
                    ((Button) pane.lookupButton(ButtonType.CLOSE)).fire();
                }
            }
            return null;
        });
    }

    private void resize(int width, int height) throws Exception {
        fx(() -> { stage.setMaximized(false); return null; });
        await(() -> !stage.isMaximized());
        var visual = fx(() -> javafx.stage.Screen.getPrimary().getVisualBounds());
        double targetW = Math.min(width, Math.max(stage.getMinWidth(), visual.getWidth()));
        double targetH = Math.min(height, Math.max(stage.getMinHeight(), visual.getHeight()));
        fx(() -> {
            stage.setWidth(targetW);
            stage.setHeight(targetH);
            stage.setX(visual.getMinX());
            stage.setY(visual.getMinY());
            return null;
        });
        await(() -> Math.abs(stage.getWidth() - targetW) <= 4 && Math.abs(stage.getHeight() - targetH) <= 4
                && stage.getScene().getWidth() >= targetW - 36 && stage.getScene().getWidth() <= targetW
                && stage.getScene().getHeight() >= targetH - 56 && stage.getScene().getHeight() <= targetH);
        fx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            Node primary = stage.getScene().lookup("#export-records");
            assertTrue(primary.localToScene(primary.getBoundsInLocal()).getMaxX() < stage.getScene().getWidth());
            return null;
        });
    }

    private void capture(Stage stage, Path file) throws Exception {
        if (!screenshotsEnabled()) return;
        await(() -> {
            Node main = stage.getScene().lookup(".main-stage");
            return main instanceof BorderPane pane && pane.getCenter() != null && pane.getCenter().getOpacity() == 1
                    && stage.getScene().lookup(".nav-button:selected") != null;
        });
        captureScene(stage.getScene(), file);
    }

    private void captureScene(Scene scene, Path file) throws Exception {
        if (!screenshotsEnabled()) return;
        await(() -> scene.lookup(".popover-card") == null || scene.lookup(".popover-card").getOpacity() == 1);
        BufferedImage screenshot = fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var params = new javafx.scene.SnapshotParameters();
            params.setFill(javafx.scene.paint.Color.web("#101213"));
            Window window = scene.getWindow();
            params.setTransform(javafx.scene.transform.Transform.scale(window.getRenderScaleX(), window.getRenderScaleY()));
            var shot = scene.getRoot().snapshot(params, null);
            int width = (int) shot.getWidth();
            int height = (int) shot.getHeight();
            int[] pixels = new int[width * height];
            shot.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
            BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            result.setRGB(0, 0, width, height, pixels, 0, width);
            return result;
        });
        assertTrue(ImageIO.write(screenshot, "png", file.toFile()));
    }

    private void fill(String selector, String value) throws Exception {
        fx(() -> { ((TextField) dialog().lookup(selector)).setText(value); return null; });
    }

    private void choose(String selector, int index) throws Exception {
        fx(() -> { ((ComboBox<?>) dialog().lookup(selector)).getSelectionModel().select(index); return null; });
    }

    private void selectRow(int index) throws Exception {
        fx(() -> { root("#records-table", TableView.class).getSelectionModel().select(index); return null; });
    }

    private void verifyBackupsDialog(Path evidence) throws Exception {
        fx(() -> {
            root("#workspace-menu", MenuButton.class).getItems().get(1).fire();
            return null;
        });
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w -> w != stage));
        Thread.sleep(150);
        fx(() -> {
            DialogPane backupsPane = dialog();
            TableView<?> table = (TableView<?>) backupsPane.lookup("#records-table");
            assertNotNull(table);
            assertTrue(table.getItems().size() >= 1, "Automatic rolling backup should be listed");
            Button create = (Button) backupsPane.lookup("#create-backup-btn");
            assertNotNull(create);
            create.fire();
            return null;
        });
        awaitNotice("Verified backup created.");
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w -> w != stage));
        Thread.sleep(150);
        captureScene(dialog().getScene(), evidence.resolve("workspace-backups-dialog.png"));
        fx(() -> {
            DialogPane reopened = dialog();
            TableView<?> table = (TableView<?>) reopened.lookup("#records-table");
            assertTrue(table.getItems().size() >= 2, "Manual backup should now appear alongside Auto snapshot");
            reopened.getScene().getWindow().hide();
            return null;
        });

        // Verify full-workspace restore reverts both records and business settings together.
        String branchBefore = fx(() -> app.settings().branch());
        BackupEntry snapshotBeforeChange = app.store().createBackup(BackupEntry.Kind.MANUAL);
        WorkspaceSettings changed = new WorkspaceSettings(app.settings().gymName(), "Temporary Override Branch",
                app.settings().location(), app.settings().opens(), app.settings().closes(),
                app.settings().openDays(), app.settings().paymentMethod(), app.settings().renewalBadge());
        fx(() -> {
            try {
                app.saveSettings(changed);
                app.restoreWorkspaceBackup(snapshotBeforeChange.file());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
            assertEquals(branchBefore, app.settings().branch());
            return null;
        });
    }

    private void verifyV140DesktopFeatures(Path evidence) throws Exception {
        resize(1366, 768);
        press("#nav-reports");
        await(() -> root("#page-reports", Pane.class) != null && root("#report-kpi-revenue", Label.class) != null);
        Thread.sleep(220);
        fx(() -> {
            assertNotNull(root("#report-kpi-revenue", Label.class).getText());
            assertTrue(root("#records-table", TableView.class).getItems().size() >= 4);
            return null;
        });
        capture(stage, evidence.resolve("reports.png"));
        resize(960, 620);
        fx(() -> {
            Pane page = root("#page-reports", Pane.class);
            javafx.scene.control.ScrollPane scroller = null;
            for (Node parent = page.getParent(); parent != null; parent = parent.getParent()) {
                if (parent instanceof javafx.scene.control.ScrollPane scroll && scroll.getContent() == page) {
                    scroller = scroll;
                    break;
                }
            }
            assertNotNull(scroller);
            assertTrue(page.getHeight() > scroller.getViewportBounds().getHeight());
            scroller.setVvalue(1);
            return null;
        });
        resize(1366, 768);
        for (String tabId : List.of("#report-tab-memberships", "#report-tab-renewals", "#report-tab-ledger", "#report-tab-revenue")) {
            press(tabId);
            Thread.sleep(100);
        }
        press("#nav-payments");
        await(() -> root("#records-table", TableView.class) != null);
        selectRow(0);
        clickAction("Details");
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w -> w != stage)
                && dialog().lookup("#receipt-save-pdf") != null);
        Thread.sleep(150);
        captureScene(dialog().getScene(), evidence.resolve("receipt-details.png"));
        fx(() -> {
            ((Button) dialog().lookupButton(ButtonType.CLOSE)).fire();
            return null;
        });
        fx(() -> {
            root("#workspace-menu", MenuButton.class).getItems().stream()
                    .filter(item -> "Import CSV…".equals(item.getText())).findFirst().orElseThrow().fire();
            return null;
        });
        await(() -> Window.getWindows().stream().filter(Window::isShowing).anyMatch(w -> w != stage)
                && dialog().lookup("#csv-import-kind") != null);
        Thread.sleep(150);
        captureScene(dialog().getScene(), evidence.resolve("csv-import.png"));
        fx(() -> {
            ((Button) dialog().lookupButton(ButtonType.CANCEL)).fire();
            return null;
        });
    }

    private void clickAction(String text) throws Exception {
        fx(() -> {
            Button target = stage.getScene().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
            assertFalse(target.isDisabled(), text);
            target.fire();
            return null;
        });
    }

    private <T> T root(String selector, Class<T> type) {
        return type.cast(stage.getScene().getRoot().lookup(selector));
    }


    private void verifyOperations(Path evidence) throws Exception {
        press("#nav-operations");
        await(() -> stage.getScene().lookup("#page-operations") != null);
        await(() -> operationsButton("Continue as Owner") != null && !operationsButton("Continue as Owner").isDisabled());
        fx(() -> { operationsButton("Continue as Owner").fire(); return null; });
        await(() -> operationsButton("Check out") != null && !operationsButton("Check in").isDisabled());
        capture(stage, evidence.resolve("operations-attendance.png"));
        fx(() -> { operationsButton("Attendance history").fire(); return null; });
        await(() -> operationsButton("Export CSV") != null && !operationsButton("Export CSV").isDisabled());
        fx(() -> { operationsButton("Trainer schedules").fire(); return null; });
        await(() -> operationsButton("Add schedule") != null && !operationsButton("Add schedule").isDisabled());
        capture(stage, evidence.resolve("operations-schedule.png"));
        await(() -> operationsButton("Sign out") != null && !operationsButton("Sign out").isDisabled());
        fx(() -> { operationsButton("Sign out").fire(); return null; });
        await(() -> operationsButton("Continue as Trainer") != null);
        fx(() -> { operationsButton("Continue as Trainer").fire(); return null; });
        await(() -> operationsButton("Apply") != null && !operationsButton("Apply").isDisabled());
        assertNull(fx(() -> operationsButton("Check in")));
        assertNull(fx(() -> operationsButton("Add schedule")));
        assertNull(fx(() -> operationsButton("Staff")));
        press("#nav-dashboard");
        press("#nav-operations");
        await(() -> operationsButton("Continue as Owner") != null && !operationsButton("Continue as Owner").isDisabled());
        fx(() -> { operationsButton("Continue as Owner").fire(); return null; });
        await(() -> operationsButton("Check in") != null && !operationsButton("Check in").isDisabled());
        fx(() -> {
            root("#workspace-menu", MenuButton.class).getItems().stream()
                    .filter(item -> item.getText().startsWith("Reset demo records"))
                    .findFirst().orElseThrow().fire();
            return null;
        });
        fireDialog();
        await(() -> operationsButton("Continue as Owner") != null);
        assertNull(fx(() -> operationsButton("Sign out")));
        press("#nav-dashboard");
    }


    private void verifyLiveOperationsLock() throws Exception {
        switchWorkspace("Switch to live workspace", "Live workspace opened.");
        fx(() -> {
            var operations = app.operations();
            var owner = operations.createOwner("test.owner", "Synthetic owner", "test owner password".toCharArray());
            operations.addStaff(owner, "test.desk", "Synthetic desk", in.ironline.persistence.OperationsStore.Role.FRONT_DESK,
                    null, "test desk password".toCharArray());
            operations.signOut(owner);
            app.lockLive();
            return null;
        });
        assertNull(fx(() -> stage.getScene().lookup("#export-records")));
        fx(() -> { lockedButton("Staff sign-in").fire(); return null; });
        await(() -> operationsButton("Sign in") != null);
        signIntoOperations("test.desk", "test desk password");
        await(() -> operationsButton("Attendance") != null
                && operationsButton("Sign out") != null
                && !operationsButton("Sign out").isDisabled()
                && !stage.getScene().getRoot().isDisabled());
        assertNull(fx(() -> operationsButton("Unlock workspace")));
        assertNull(fx(() -> stage.getScene().lookup("#nav-reports")));
        fx(() -> {
            Button signOut = operationsButton("Sign out");
            assertFalse(signOut.isDisabled(), "Sign out must be enabled before firing");
            signOut.fire();
            return null;
        });
        await(() -> stage.getScene().lookup("#export-records") == null && hasLockedButton("Staff sign-in"));
        fx(() -> { lockedButton("Staff sign-in").fire(); return null; });
        await(() -> operationsButton("Sign in") != null);
        signIntoOperations("test.owner", "test owner password");
        await(() -> operationsButton("Unlock workspace") != null && !operationsButton("Unlock workspace").isDisabled());
        fx(() -> { operationsButton("Unlock workspace").fire(); return null; });
        await(() -> stage.getScene().lookup("#export-records") != null);
        assertNotNull(fx(() -> stage.getScene().lookup("#nav-reports")));
        press("#nav-dashboard");
    }

    private boolean hasLockedButton(String label) {
        return stage.getScene() != null && stage.getScene().getRoot().lookupAll(".button").stream()
                .filter(Button.class::isInstance).map(Button.class::cast)
                .anyMatch(button -> label.equals(button.getText()));
    }

    private Button lockedButton(String label) {
        return stage.getScene().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(button -> label.equals(button.getText())).findFirst().orElseThrow();
    }

    private void signIntoOperations(String username, String password) throws Exception {
        fx(() -> {
            var operationsPage = stage.getScene().lookup("#page-operations");
            TextField login = operationsPage.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                    .map(TextField.class::cast).filter(field -> "Username".equals(field.getPromptText()))
                    .findFirst().orElseThrow();
            login.setText(username);
            ((javafx.scene.control.PasswordField) operationsPage.lookup(".password-field")).setText(password);
            operationsButton("Sign in").fire();
            return null;
        });
    }


    private Button operationsButton(String label) {
        var page = stage.getScene().lookup("#page-operations");
        if (page == null) return null;
        return page.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> label.equals(button.getText())).findFirst().orElse(null);
    }


    private DialogPane dialog() {
        return Window.getWindows().stream().filter(Window::isShowing).filter(window -> window != stage)
                .map(window -> window.getScene().getRoot()).filter(DialogPane.class::isInstance)
                .map(DialogPane.class::cast).findFirst().orElseThrow();
    }

    private String error() { return ((Label) dialog().lookup("#form-error")).getText(); }

    private void press(String selector) throws Exception {
        fx(() -> {
            ButtonBase button = root(selector, ButtonBase.class);
            if (selector.startsWith("#nav-")) button.requestFocus();
            button.fire();
            return null;
        });
    }

    private void fireDialog() throws Exception {
        fx(() -> { ((Button) dialog().lookup("#dialog-submit")).fire(); return null; });
    }

    private void awaitNotice(String expected) throws Exception {
        await(() -> {
            Label notice = root("#save-notice", Label.class);
            return notice != null && expected.equals(notice.getText());
        });
    }

    private void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            if (fxError.get() != null) throw new AssertionError("JavaFX thread error", fxError.get());
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(35);
        }
        fail("Timed out waiting for the expected desktop state.");
    }

    private static boolean hasNodeFocus(Scene scene, Node node) {
        return node != null && (node.isFocused()
                || (scene != null && scene.getWindow() != null && !scene.getWindow().isFocused() && scene.getFocusOwner() == node));
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(8, TimeUnit.SECONDS);
    }
}
