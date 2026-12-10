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
        HBox header = RecordPages.header("Gym overview", "Your gym at a glance.",
                Ui.row(14, actions, Glyph.PLANS.draw(16), Ui.label(date, "overview-date")));
        GridPane primary = split(60, collections(view, shell, scroll), expiring(shell, view));
        long assigned = shell.data().trainers().stream().filter(t -> !view.roster(t.id()).isEmpty()).count();
        Node members = summary("Members", shell.data().members().size(), view.count(ACTIVE) + " active  ·  "
                + view.count(EXPIRING) + " expiring", Glyph.MEMBERS, () -> shell.showMembers("All statuses"));
        Node trainers = summary("Trainers", shell.data().trainers().size(), assigned + " with assigned members",
                Glyph.TRAINERS, () -> shell.navigate(Shell.Section.TRAINERS));
        GridPane metrics = new GridPane();
        metrics.setHgap(12);
        for (double share : new double[]{31, 31, 38}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(share);
            metrics.getColumnConstraints().add(column);
        }
        metrics.addRow(0, members, trainers, breakdown(shell, view));
        VBox content = new VBox(10, header, primary, metrics, activity(shell));
        VBox.setVgrow(primary, Priority.ALWAYS);
        content.getStyleClass().add("dashboard-page");
        scroll.setFitToHeight(true);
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
        Button button = Ui.button("", null, "summary-button", action);
        button.setGraphic(body);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(title + ", " + value + ", " + note);
        return button;
    }

    private static GridPane split(double primary, Node left, Node right) {
        GridPane row = new GridPane();
        row.setHgap(12);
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
        frame.prefHeightProperty().bind(Bindings.max(106, Bindings.min(156, viewport.heightProperty().subtract(600))));
        VBox.setVgrow(frame, Priority.ALWAYS);
        return Ui.panel("chart-panel", 4,
                Ui.row(6, Glyph.PAYMENTS.draw(18), Ui.label("All-time revenue", "section-title"), Ui.space(), ledger),
                revenue, frame, Ui.label("Last six months   ·   " + money(total) + " collected", "chart-caption"));
    }

    private static VBox breakdown(Shell shell, GymOverview view) {
        long members = shell.data().members().size();
        long active = view.count(ACTIVE) + view.count(EXPIRING);
        StackPane ring = new StackPane();
        ring.setMinSize(76, 76);
        ring.setPrefSize(76, 76);
        ring.setMaxSize(76, 76);
        Circle track = new Circle(32, Color.TRANSPARENT);
        track.setStroke(Color.web("#43493c"));
        track.setStrokeWidth(5);
        Arc arc = new Arc(0, 0, 32, 32, 90, members == 0 ? 0 : -360.0 * active / members);
        arc.setType(ArcType.OPEN);
        arc.setFill(Color.TRANSPARENT);
        arc.setStroke(Color.web("#adc98b"));
        arc.setStrokeWidth(5);
        arc.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        Pane dial = new Pane(track, arc);
        track.setCenterX(38); track.setCenterY(38);
        arc.setCenterX(38); arc.setCenterY(38);
        VBox number = new VBox(0, Ui.label((members == 0 ? 0 : Math.round(100.0 * active / members)) + "%", "dial-number"), Ui.label("current", "dial-label"));
        number.setAlignment(Pos.CENTER);
        ring.getChildren().addAll(dial, number);
        Button activeMembers = Ui.button("", null, "dial-button", () -> shell.showMembers("Active + expiring"));
        activeMembers.setGraphic(ring);
        activeMembers.setAccessibleText(active + " active memberships, including renewals due. Open directory");

        VBox rows = new VBox(3);
        for (Membership.Status status : List.of(ACTIVE, EXPIRING)) {
            Button row = Ui.button(status + "    " + view.count(status), null, "health-link",
                    () -> shell.showMembers(status.toString()));
            rows.getChildren().add(row);
        }
        var other = new javafx.scene.control.MenuButton("Other    " + (members - active));
        other.getStyleClass().add("health-menu");
        for (Membership.Status status : List.of(EXPIRED, UPCOMING, NONE)) {
            other.getItems().add(action(status + "    " + view.count(status), () -> shell.showMembers(status.toString())));
        }
        rows.getChildren().add(other);
        return Ui.panel("breakdown-panel", 2, Ui.label("Membership health", "section-title"),
                Ui.row(12, activeMembers, rows));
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
        return Ui.panel("feed-panel", 8, Ui.row(8, Glyph.ACTIVITY.draw(18), Ui.label("Recent activity", "section-title")), items);
    }

    private static VBox expiring(Shell shell, GymOverview view) {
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
            avatar.visibleProperty().bind(row.widthProperty().greaterThan(320));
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
        Button outstanding = Ui.button("Unpaid subscriptions (" + unpaid + ")", Glyph.ARROW, "text-button",
                () -> shell.showMemberships("Unpaid"));
        outstanding.setId("view-unpaid");
        return Ui.panel("feed-panel", 5, Ui.row(8, Glyph.PLANS.draw(18), title, Ui.space(), viewAll), items, outstanding);
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }
}
