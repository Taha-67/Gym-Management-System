package in.ironline.ui;

import in.ironline.model.Activity;
import in.ironline.model.Membership;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static in.ironline.model.Membership.Status.*;
import static in.ironline.service.Formats.money;

final class Dashboard {

    private Dashboard() {}

    static Node build(Shell shell, GymOverview view) {
        String date = shell.today().format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Formats.INDIA));
        HBox quickActions = Ui.row(8,
                Ui.button("Member", Glyph.PLUS, "secondary", () -> shell.forms().member(null)),
                Ui.button("Subscription", Glyph.PLUS, "secondary", () -> shell.forms().membership(null)),
                Ui.button("Record fee", Glyph.PAYMENTS, "primary", () -> shell.forms().payment(null)));
        quickActions.setAlignment(Pos.CENTER_RIGHT);

        ScrollPane scroll = new ScrollPane();
        Node kpiBand = metrics(shell, view);
        Node middleRow = split(57, collections(view, shell, scroll), expiring(shell, view, scroll));
        Node bottomRow = split(57, activity(shell), breakdown(shell, view));

        VBox content = new VBox(10,
                RecordPages.header("Gym overview", date, quickActions),
                kpiBand,
                middleRow,
                bottomRow);
        content.getStyleClass().add("dashboard-page");
        scroll.setContent(content);
        scroll.getStyleClass().add("dashboard-scroll");
        // The standard scroll skin caches this viewport, including all of its type.
        // Keep the dashboard live when Windows renders at a fractional display scale.
        scroll.skinProperty().addListener((property, oldSkin, skin) -> {
            Node viewport = scroll.lookup(".viewport");
            if (viewport != null) viewport.setCache(false);
        });
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPannable(false);

        return scroll;
    }

    private static Node metrics(Shell shell, GymOverview view) {
        GridPane strip = new GridPane();
        strip.getStyleClass().add("kpi-grid");
        int assigned = shell.data().trainers().stream().mapToInt(t -> view.roster(t.id()).size()).sum();
        List<Button> metrics = List.of(
                metric("Members", shell.data().members().size(), "Registered", () -> shell.showMembers("All statuses")),
                metric("Active memberships", view.count(ACTIVE) + view.count(EXPIRING), "Including renewals due",
                        () -> shell.showMembers("Active + expiring")),
                metric("Renewals due", view.count(EXPIRING), "Within seven days", shell::showExpiring),
                metric("Trainers", shell.data().trainers().size(), assigned + " members assigned",
                        () -> shell.navigate(Shell.Section.TRAINERS)));
        for (int i = 0; i < metrics.size(); i++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(25);
            strip.getColumnConstraints().add(col);
            strip.add(metrics.get(i), i, 0);
        }
        return strip;
    }

    private static Button metric(String title, long value, String note, Runnable action) {
        Button button = Ui.button("", null, "kpi-card", action);
        button.setGraphic(new VBox(3, Ui.label(title, "metric-label"), Ui.label(Long.toString(value), "metric-value"),
                Ui.label(note, "metric-note")));
        button.setAccessibleText(title + ", " + value + ", " + note);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    private static GridPane split(double primary, Node left, Node right) {
        GridPane row = new GridPane();
        row.setHgap(14);
        for (double percent : new double[]{primary, 100 - primary}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(percent);
            row.getColumnConstraints().add(column);
        }
        row.addRow(0, left, right);
        return row;
    }

    private static VBox collections(GymOverview view, Shell shell, ScrollPane viewport) {
        Map<YearMonth, BigDecimal> months = view.monthlyRevenue(6);
        BigDecimal total = months.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Label revenue = Ui.label(money(view.revenue()), "metric-value");
        revenue.getStyleClass().add("headline-amount");
        Button ledger = Ui.button("Payments", Glyph.ARROW_UP_RIGHT, "text-button",
                () -> shell.navigate(Shell.Section.PAYMENTS));
        Node chart = total.signum() == 0
                ? Ui.empty("No collections in six months", "Payments appear here by receipt date.")
                : DashboardCharts.collectionsChart(months, YearMonth.from(shell.today()));
        StackPane frame = new StackPane(chart);
        frame.prefHeightProperty().bind(Bindings.max(112, Bindings.min(274, viewport.heightProperty().subtract(540))));
        VBox.setVgrow(frame, Priority.ALWAYS);
        return Ui.panel("chart-panel", 4,
                Ui.row(6, Ui.label("Recorded revenue", "section-title"), Ui.space(), ledger),
                revenue, frame, Ui.label("Last six months   ·   " + money(total) + " collected", "chart-caption"));
    }

    private static VBox breakdown(Shell shell, GymOverview view) {
        VBox rows = new VBox(0);
        long members = shell.data().members().size();
        for (Membership.Status status : List.of(ACTIVE, EXPIRING, EXPIRED, UPCOMING, NONE)) {
            long count = view.count(status);
            ProgressBar bar = new ProgressBar(members == 0 ? 0 : (double) count / members);
            bar.getStyleClass().addAll("distribution", RecordPages.statusColor(status));
            bar.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(bar, Priority.ALWAYS);
            Label name = Ui.label(status.toString(), "legend-label");
            name.setMinWidth(95);
            Label value = Ui.label(Long.toString(count), "legend-value");
            HBox line = Ui.row(12, name, bar, value);
            Button row = Ui.button("", null, "distribution-row", () -> shell.showMembers(status.toString()));
            row.setMaxWidth(Double.MAX_VALUE);
            line.prefWidthProperty().bind(row.widthProperty().subtract(18));
            row.setGraphic(line);
            row.setAccessibleText(status + ", " + count + " members. Open directory");
            rows.getChildren().add(row);
        }
        return Ui.panel("breakdown-panel", 4, Ui.label("Membership status", "section-title"), rows);
    }

    private static VBox activity(Shell shell) {
        VBox items = new VBox(2);
        for (Activity event : shell.data().activity().stream().limit(3).toList()) {
            Glyph icon = switch (event.kind()) {
                case MEMBER -> Glyph.MEMBERS;
                case TRAINER -> Glyph.TRAINERS;
                case MEMBERSHIP -> Glyph.PLANS;
                case PAYMENT -> Glyph.PAYMENTS;
            };
            StackPane tile = new StackPane(icon.draw(15));
            tile.getStyleClass().addAll("event-icon", event.kind() == Activity.Kind.PAYMENT ? "event-accent" : "event-neutral");
            Label detail = Ui.label(event.detail(), "muted");
            detail.setTooltip(new Tooltip(event.detail()));
            VBox words = new VBox(2, Ui.label(event.title(), "item-title"), detail);
            words.setMinWidth(0);
            HBox row = Ui.row(10, tile, words, Ui.space(), Ui.label(stamp(shell, event.date()), "time-label"));
            Button open = Ui.button("", null, "feed-action", () -> {
                switch (event.kind()) {
                    case MEMBER -> shell.navigate(Shell.Section.MEMBERS);
                    case TRAINER -> shell.navigate(Shell.Section.TRAINERS);
                    case MEMBERSHIP -> shell.navigate(Shell.Section.MEMBERSHIPS);
                    case PAYMENT -> shell.navigate(Shell.Section.PAYMENTS);
                }
            });
            row.prefWidthProperty().bind(open.widthProperty().subtract(12));
            open.setGraphic(row);
            open.setMaxWidth(Double.MAX_VALUE);
            open.setAccessibleText(event.title() + ". " + event.detail());
            items.getChildren().add(open);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("Registrations, allocations and payments will appear here.", "empty-line"));
        }
        return Ui.panel("feed-panel", 8, Ui.label("Recent activity", "section-title"), items);
    }

    private static VBox expiring(Shell shell, GymOverview view, ScrollPane viewport) {
        Label title = Ui.label("Renewal queue", "section-title");
        List<Membership> memberships = view.expiring();
        VBox items = new VBox(2);
        for (Membership membership : memberships.stream().limit(4).toList()) {
            String name = view.memberName(membership);
            long days = ChronoUnit.DAYS.between(shell.today(), membership.end());
            String time = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
            Label person = Ui.label(name, "item-title");
            person.setTooltip(new Tooltip(name));
            boolean unpaid = view.payment(membership.id()) == null;
            VBox words = new VBox(2, person,
                    Ui.label(membership.planName() + " · " + membership.end().format(Formats.SHORT_DATE)
                            + (unpaid ? " · Unpaid" : ""), "muted"));
            words.setMinWidth(0);
            Label remaining = Ui.label(time, "renewal-days");
            remaining.setTooltip(new Tooltip("Expires " + Formats.date(membership.end())));

            HBox actions = Ui.row(5);
            if (unpaid) {
                Button payBtn = Ui.button("Pay", null, "mini-warning", () -> shell.forms().payment(membership));
                actions.getChildren().add(payBtn);
            }
            Button renewBtn = Ui.button("Renew", null, "mini-accent", () -> shell.forms().renew(membership));
            actions.getChildren().add(renewBtn);

            Button details = Ui.button("", null, "renewal-name", () -> shell.forms().membershipDetails(membership, view));
            details.setGraphic(words);
            details.setAccessibleText("Subscription details for " + name);
            HBox row = Ui.row(8, details, Ui.space(), remaining, actions);
            row.getStyleClass().add("dashboard-list-row");
            if (items.getChildren().size() == 3) {
                row.visibleProperty().bind(viewport.heightProperty().greaterThanOrEqualTo(760));
                row.managedProperty().bind(row.visibleProperty());
            }
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("No active subscriptions expire within seven days.", "empty-line"));
        }
        Button viewAll = Ui.button("View all (" + memberships.size() + ")", Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        long unpaid = shell.data().memberships().stream().filter(term -> view.payment(term.id()) == null).count();
        Button outstanding = Ui.button("Unpaid subscriptions (" + unpaid + ")", Glyph.ARROW, "text-button",
                () -> shell.showMemberships("Unpaid"));
        outstanding.setId("view-unpaid");
        return Ui.panel("feed-panel", 5, Ui.row(8, title, Ui.space(), viewAll), items, outstanding);
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }
}
