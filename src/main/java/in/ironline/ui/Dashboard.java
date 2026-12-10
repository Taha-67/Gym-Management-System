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
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.control.MenuButton;
import javafx.scene.paint.Color;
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
        javafx.scene.control.MenuButton actions = new javafx.scene.control.MenuButton("Quick actions");
        actions.setId("dashboard-actions");
        actions.getStyleClass().add("workspace-menu");
        actions.getItems().addAll(action("Register member", () -> shell.forms().member(null)),
                action("Add subscription", () -> shell.forms().membership(null)),
                action("Record fee", () -> shell.forms().payment(null)));
        ScrollPane scroll = new ScrollPane();
        HBox dateLine = Ui.row(8, Glyph.PLANS.draw(16), Ui.label(date, "overview-date"));
        VBox headerActions = new VBox(5, dateLine, actions);
        headerActions.setAlignment(Pos.TOP_RIGHT);
        HBox header = RecordPages.header("Gym overview", "Your gym at a glance.", headerActions);
        header.setFillHeight(false);
        header.getChildren().getFirst().setTranslateY(3);
        header.setMinHeight(Region.USE_PREF_SIZE);
        header.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(scroll.getHeight() - 585, 64, 92), scroll.heightProperty()));
        header.setMaxHeight(Region.USE_PREF_SIZE);
        GridPane primary = split(60, collections(view, shell, scroll), expiring(shell, view));
        long assigned = shell.data().trainers().stream().filter(t -> !view.roster(t.id()).isEmpty()).count();
        Node members = summary("Members", shell.data().members().size(), view.count(ACTIVE) + " active  ·  "
                + view.count(EXPIRING) + " expiring  ·  " + view.count(UPCOMING) + " upcoming", Glyph.MEMBERS, () -> shell.showMembers("All statuses"));
        long trainersCount = shell.data().trainers().size();
        Node trainers = summary("Trainers", trainersCount, assigned + " with assignments  ·  "
                + (trainersCount - assigned) + " unassigned", Glyph.TRAINERS, () -> shell.navigate(Shell.Section.TRAINERS));
        GridPane metrics = new GridPane();
        metrics.setHgap(15);
        metrics.setId("dashboard-metrics");
        for (double share : new double[]{32.3, 31.7, 36}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(share);
            metrics.getColumnConstraints().add(column);
        }
        metrics.addRow(0, members, trainers, breakdown(shell, view));
        VBox content = new VBox(13, header, primary, metrics, activity(shell));
        content.getStyleClass().add("dashboard-page");
        final var compact = javafx.css.PseudoClass.getPseudoClass("compact");
        content.pseudoClassStateChanged(compact, true);
        scroll.heightProperty().addListener((observable, previous, height) ->
                content.pseudoClassStateChanged(compact, height.doubleValue() < 673));
        scroll.setFitToHeight(false);
        scroll.setContent(content);
        scroll.getStyleClass().add("dashboard-scroll");
        Ui.keepViewportLive(scroll);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPannable(false);

        return scroll;
    }

    private static javafx.scene.control.MenuItem action(String title, Runnable run) {
        var item = new javafx.scene.control.MenuItem(title);
        item.setOnAction(event -> run.run());
        return item;
    }

    private static Button summary(String title, long value, String note, Glyph icon, Runnable action) {
        VBox body = new VBox(4, Ui.row(8, icon.draw(18), Ui.label(title, "metric-label")),
                Ui.label(Long.toString(value), "metric-value"), Ui.label(note, "summary-note"));
        Pane illustration = icon.draw(74);
        illustration.getStyleClass().add("summary-illustration");
        StackPane graphic = new StackPane(illustration, body);
        StackPane.setAlignment(illustration, Pos.CENTER_RIGHT);
        StackPane.setAlignment(body, Pos.CENTER_LEFT);
        Button button = Ui.button("", null, "summary-button", action);
        graphic.prefWidthProperty().bind(button.widthProperty().subtract(46));
        button.setGraphic(graphic);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(title + ", " + value + ", " + note);
        return button;
    }

    private static GridPane split(double primary, Node left, Node right) {
        GridPane row = new GridPane();
        row.setHgap(15);
        row.setId("dashboard-primary");
        for (double percent : new double[]{primary, 100 - primary}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(percent);
            row.getColumnConstraints().add(column);
        }
        row.addRow(0, left, right);
        row.setMaxHeight(Region.USE_PREF_SIZE);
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
        frame.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(viewport.getHeight() - 550, 103, 132), viewport.heightProperty()));
        VBox.setVgrow(frame, Priority.ALWAYS);
        return Ui.panel("chart-panel", 1,
                Ui.row(10, Glyph.CHART.draw(18), Ui.label("Total revenue", "section-title"), Ui.space(), ledger),
                Ui.row(16, revenue, Ui.label("Last 6 months", "chart-period")), frame);
    }

    private static VBox breakdown(Shell shell, GymOverview view) {
        long members = shell.data().members().size();
        long active = view.count(ACTIVE) + view.count(EXPIRING);
        StackPane ring = new StackPane();
        ring.setMinSize(76, 76);
        ring.setPrefSize(76, 76);
        ring.setMaxSize(76, 76);
        Circle track = new Circle(38, 38, 34, Color.TRANSPARENT);
        track.setStroke(Color.web("#68716a"));
        track.setStrokeWidth(8);
        Pane dial = new Pane(track);
        if (members > 0) {
            double activeAngle = 360.0 * view.count(ACTIVE) / members;
            double expiringAngle = 360.0 * view.count(EXPIRING) / members;
            dial.getChildren().addAll(segment(90, activeAngle, "#b7e680"),
                    segment(90 - activeAngle, expiringAngle, "#efcf65"));
        }
        VBox number = new VBox(0, Ui.label((members == 0 ? 0 : Math.round(100.0 * active / members)) + "%", "dial-number"), Ui.label("current", "dial-label"));
        number.setAlignment(Pos.CENTER);
        ring.getChildren().addAll(dial, number);
        Button activeMembers = Ui.button("", null, "dial-button", () -> shell.showMembers("Active + expiring"));
        activeMembers.setGraphic(ring);
        activeMembers.setAccessibleText(active + " active memberships, including renewals due. Open directory");

        VBox rows = new VBox(4);
        HBox.setHgrow(rows, Priority.ALWAYS);
        for (Membership.Status status : List.of(ACTIVE, EXPIRING)) {
            long count = view.count(status);
            Button row = Ui.button("", null, "health-link", () -> shell.showMembers(status.toString()));
            HBox entry = healthEntry(status.toString(), count, members, status == ACTIVE ? "active-dot" : "expiring-dot");
            entry.prefWidthProperty().bind(row.widthProperty().subtract(23));
            row.setGraphic(entry);
            row.setAccessibleText(status + ", " + count);
            row.setMaxWidth(Double.MAX_VALUE);
            rows.getChildren().add(row);
        }
        MenuButton other = new MenuButton();
        other.setGraphic(healthEntry("Other", members - active, members, "other-dot"));
        ((HBox) other.getGraphic()).prefWidthProperty().bind(other.widthProperty().subtract(23));
        other.setAccessibleText("Other membership statuses");
        other.setMaxWidth(Double.MAX_VALUE);
        other.getStyleClass().add("health-menu");
        for (Membership.Status status : List.of(EXPIRED, UPCOMING, NONE)) {
            other.getItems().add(action(status + "    " + view.count(status), () -> shell.showMembers(status.toString())));
        }
        rows.getChildren().add(other);
        return Ui.panel("breakdown-panel", 8,
                Ui.row(9, Glyph.HEALTH.draw(19), Ui.label("Membership health", "section-title")),
                Ui.row(16, activeMembers, rows));
    }

    private static Arc segment(double start, double sweep, String color) {
        Arc arc = new Arc(38, 38, 34, 34, start, -sweep);
        arc.setType(ArcType.OPEN);
        arc.setFill(Color.TRANSPARENT);
        arc.setStroke(Color.web(color));
        arc.setStrokeWidth(8);
        return arc;
    }

    private static HBox healthEntry(String label, long count, long total, String color) {
        Circle dot = new Circle(5);
        dot.getStyleClass().add(color);
        long percent = total == 0 ? 0 : Math.round(100.0 * count / total);
        return Ui.row(9, dot, Ui.label(label, "health-label"), Ui.space(),
                Ui.label(count + " (" + percent + "%)", "health-count"));
    }

    private static VBox activity(Shell shell) {
        VBox items = new VBox();
        for (Activity event : shell.data().activity().stream().limit(3).toList()) {
            Glyph icon = switch (event.kind()) {
                case MEMBER -> Glyph.MEMBERS;
                case TRAINER -> Glyph.TRAINERS;
                case MEMBERSHIP -> Glyph.PLANS;
                case PAYMENT -> Glyph.PAYMENTS;
            };
            StackPane tile = new StackPane(icon.draw(19));
            tile.getStyleClass().addAll("event-icon", event.kind() == Activity.Kind.PAYMENT ? "event-accent" : "event-neutral");
            Label detail = Ui.label(event.detail(), "muted");
            detail.setTooltip(new Tooltip(event.detail()));
            VBox words = new VBox(2, Ui.label(event.title(), "item-title"), detail);
            words.setMinWidth(0);
            HBox row = Ui.row(18, tile, words, Ui.space(), Ui.label(stamp(shell, event.date()), "time-label"));
            Button open = Ui.button("", null, "feed-action", () -> {
                switch (event.kind()) {
                    case MEMBER -> shell.navigate(Shell.Section.MEMBERS);
                    case TRAINER -> shell.navigate(Shell.Section.TRAINERS);
                    case MEMBERSHIP -> shell.navigate(Shell.Section.MEMBERSHIPS);
                    case PAYMENT -> shell.navigate(Shell.Section.PAYMENTS);
                }
            });
            row.prefWidthProperty().bind(open.widthProperty().subtract(54));
            open.setGraphic(row);
            open.setMaxWidth(Double.MAX_VALUE);
            open.setAccessibleText(event.title() + ". " + event.detail());
            items.getChildren().add(open);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("Registrations, allocations and payments will appear here.", "empty-line"));
        }
        HBox heading = Ui.row(12, Glyph.ACTIVITY.draw(20), Ui.label("Recent activity", "section-title"));
        heading.getStyleClass().add("activity-heading");
        VBox panel = Ui.panel("activity-panel", 0, heading, items);
        panel.setId("dashboard-activity");
        return panel;
    }

    private static VBox expiring(Shell shell, GymOverview view) {
        Label title = Ui.label("Renewal queue", "section-title");
        List<Membership> memberships = view.expiring();
        VBox items = new VBox();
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
            if (days == 0) remaining.getStyleClass().add("renewal-today");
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
            actions.setMinWidth(Region.USE_PREF_SIZE);
            details.setMinWidth(0);
            details.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(details, Priority.ALWAYS);
            words.prefWidthProperty().bind(details.widthProperty().subtract(4));
            details.setTooltip(new Tooltip(name + " · " + membership.planName() + " · " + Formats.date(membership.end())));
            HBox row = Ui.row(6, details, remaining, actions);
            String[] parts = name.strip().split("\\s+");
            String initials = parts[0].isEmpty() ? "•" : parts[0].substring(0, 1);
            if (parts.length > 1) initials += parts[parts.length - 1].substring(0, 1);
            Label avatar = Ui.label(initials, "queue-avatar");
            avatar.visibleProperty().bind(row.widthProperty().greaterThan(300));
            avatar.managedProperty().bind(avatar.visibleProperty());
            row.getChildren().add(0, avatar);
            row.getStyleClass().add("dashboard-list-row");
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("No active subscriptions expire within seven days.", "empty-line"));
        }
        Button viewAll = Ui.button("View all (" + memberships.size() + ")", Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        long unpaid = shell.data().memberships().stream().filter(term -> view.payment(term.id()) == null).count();
        Button outstanding = Ui.button("Unpaid (" + unpaid + ")", null, "text-button",
                () -> shell.showMemberships("Unpaid"));
        outstanding.setId("view-unpaid");
        outstanding.setAccessibleText("View " + unpaid + " unpaid subscriptions");
        HBox queueHeading = Ui.row(5, Glyph.PLANS.draw(18), title, Ui.space(), outstanding, viewAll);
        queueHeading.getStyleClass().add("renewal-heading");
        return Ui.panel("renewal-panel", 3, queueHeading, items);
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }
}
