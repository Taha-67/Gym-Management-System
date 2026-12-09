package in.ironline.ui;

import in.ironline.model.Activity;
import in.ironline.model.Membership;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import javafx.animation.*;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.util.Duration;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static in.ironline.model.Membership.Status.*;
import static in.ironline.service.Formats.money;

final class Dashboard {
    private static final Interpolator EASE_OUT = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

    private Dashboard() {}

    static Node build(Shell shell, GymOverview view) {
        boolean animate = !Shell.reduceMotion();
        String date = shell.today().format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Formats.INDIA));
        HBox dateLabel = Ui.row(7, Glyph.PLANS.draw(15), Ui.label(date, "emphasis"));
        dateLabel.getStyleClass().add("dashboard-date");
        dateLabel.setMaxHeight(34);

        HBox quickActions = Ui.row(8,
                dateLabel,
                Ui.button("Member", Glyph.PLUS, "secondary", () -> shell.forms().member(null)),
                Ui.button("Subscription", Glyph.PLUS, "secondary", () -> shell.forms().membership(null)),
                Ui.button("Record fee", Glyph.PAYMENTS, "primary", () -> shell.forms().payment(null)));
        quickActions.setAlignment(Pos.CENTER_RIGHT);

        ScrollPane scroll = new ScrollPane();
        Node kpiBand = metrics(shell, view, animate);
        Node middleRow = split(57, collections(view, shell, scroll, animate), breakdown(shell, view, animate));
        Node bottomRow = split(48, activity(shell, view), expiring(shell, view));

        VBox content = new VBox(10,
                RecordPages.header("Gym overview", "Membership health, trainer capacity, and fee collections at a glance.", quickActions),
                kpiBand,
                middleRow,
                bottomRow);
        content.getStyleClass().add("dashboard-page");
        scroll.setContent(content);
        scroll.getStyleClass().add("dashboard-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPannable(false);

        if (animate) {
            staggerEntrance(kpiBand, 0);
            staggerEntrance(middleRow, 55);
            staggerEntrance(bottomRow, 110);
        }
        return scroll;
    }

    private static void staggerEntrance(Node node, long delayMs) {
        node.setOpacity(0);
        node.setTranslateY(10);
        FadeTransition fade = new FadeTransition(Duration.millis(260), node);
        fade.setToValue(1);
        fade.setInterpolator(EASE_OUT);
        TranslateTransition move = new TranslateTransition(Duration.millis(260), node);
        move.setToY(0);
        move.setInterpolator(EASE_OUT);
        ParallelTransition seq = new ParallelTransition(fade, move);
        seq.setDelay(Duration.millis(delayMs));
        seq.play();
    }

    private static Node metrics(Shell shell, GymOverview view, boolean animate) {
        GridPane band = new GridPane();
        band.setHgap(12);
        band.getStyleClass().add("kpi-grid");

        long totalMembers = shell.data().members().size();
        long activeCount = view.count(ACTIVE) + view.count(EXPIRING);
        long expiringCount = view.count(EXPIRING);
        int trainerCount = shell.data().trainers().size();
        int assignedMembers = shell.data().trainers().stream()
                .mapToInt(t -> view.roster(t.id()).size()).sum();
        int totalCapacity = shell.data().trainers().stream()
                .mapToInt(t -> t.capacity()).sum();
        long activePct = totalMembers == 0 ? 0 : Math.round((double) activeCount * 100.0 / totalMembers);
        long capPct = totalCapacity == 0 ? 0 : Math.round((double) assignedMembers * 100.0 / totalCapacity);

        VBox totalCard = kpiCard("Total members", totalMembers, "In directory",
                totalMembers + " registered", "pill-neutral", Glyph.MEMBERS, "",
                animate, () -> shell.navigate(Shell.Section.MEMBERS));

        VBox activeCard = kpiCard("Active plans", activeCount, "Includes expiring",
                activePct + "% of roster", "pill-lime", Glyph.CHECK, "metric-positive",
                animate, () -> shell.showMembers(ACTIVE.toString()));

        VBox expiringCard = kpiCard("Expiring soon", expiringCount, "Within 7 days",
                expiringCount == 0 ? "All clear" : "Needs renewal",
                expiringCount == 0 ? "pill-neutral" : "pill-amber",
                Glyph.CLOCK, expiringCount > 0 ? "metric-warning" : "",
                animate, shell::showExpiring);

        VBox trainerCard = kpiTextCard("Trainer load", assignedMembers + " / " + totalCapacity,
                trainerCount + (trainerCount == 1 ? " active coach" : " active coaches"),
                capPct + "% allocated", "pill-neutral", Glyph.TRAINERS, "",
                DashboardCharts.segmentedBar(assignedMembers, Math.max(1, totalCapacity), 5),
                () -> shell.navigate(Shell.Section.TRAINERS));

        VBox revenueCard = kpiTextCard("Recorded revenue", money(view.revenue()),
                shell.data().payments().size() + " receipts logged",
                "All-time", "pill-lime", Glyph.PAYMENTS, "metric-positive",
                null, () -> shell.navigate(Shell.Section.PAYMENTS));

        List<VBox> cards = List.of(totalCard, activeCard, expiringCard, trainerCard, revenueCard);
        for (int index = 0; index < cards.size(); index++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / cards.size());
            band.getColumnConstraints().add(column);
            band.add(cards.get(index), index, 0);
        }
        return band;
    }

    private static VBox kpiCard(String title, long value, String note, String badgeText, String badgeStyle,
                                Glyph icon, String valueStyle, boolean animate, Runnable onClick) {
        Label amount = Ui.label(Long.toString(value), "metric-value");
        if (!valueStyle.isBlank()) amount.getStyleClass().add(valueStyle);
        DashboardCharts.animateCount(amount, value, animate);
        return buildKpiTile(title, amount, note, badgeText, badgeStyle, icon, null, onClick);
    }

    private static VBox kpiTextCard(String title, String value, String note, String badgeText, String badgeStyle,
                                    Glyph icon, String valueStyle, Node bottomExtra, Runnable onClick) {
        Label amount = Ui.label(value, "metric-value");
        if (!valueStyle.isBlank()) amount.getStyleClass().add(valueStyle);
        amount.setTooltip(new Tooltip(value));
        return buildKpiTile(title, amount, note, badgeText, badgeStyle, icon, bottomExtra, onClick);
    }

    private static VBox buildKpiTile(String title, Label amount, String note, String badgeText,
                                     String badgeStyle, Glyph icon, Node bottomExtra, Runnable onClick) {
        HBox head = Ui.row(6, Ui.label(title, "metric-label"), Ui.space(), icon.draw(15));
        head.getStyleClass().add("metric-heading");

        amount.setMinWidth(Region.USE_PREF_SIZE);

        Label noteLbl = Ui.label(note, "metric-note");
        noteLbl.setMinWidth(Region.USE_PREF_SIZE);

        Label badge = Ui.label(badgeText, "kpi-pill");
        badge.getStyleClass().add(badgeStyle);
        badge.setMinWidth(Region.USE_PREF_SIZE);

        VBox tile = new VBox(5, head, amount, noteLbl);
        if (bottomExtra != null) tile.getChildren().add(bottomExtra);
        tile.getChildren().add(Ui.row(6, badge, Ui.space(), Glyph.ARROW_UP_RIGHT.draw(12)));
        tile.setMinWidth(0);
        tile.getStyleClass().addAll("kpi-card");
        tile.setCursor(javafx.scene.Cursor.HAND);
        tile.setFocusTraversable(true);
        tile.setAccessibleText(title + " " + amount.getText() + ". Activate to open.");
        tile.setOnMouseClicked(e -> onClick.run());
        tile.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                onClick.run();
                e.consume();
            }
        });
        return tile;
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

    private static VBox collections(GymOverview view, Shell shell, ScrollPane viewport, boolean animate) {
        Map<YearMonth, BigDecimal> months = view.monthlyRevenue(6);
        BigDecimal total = months.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        VBox heading = new VBox(2, Ui.label("Fee collections", "section-title"),
                Ui.label("Last six months · by payment date", "muted"));
        VBox amount = new VBox(2, Ui.label(money(total), "chart-total"), Ui.label("Period total", "muted"));
        amount.setAlignment(Pos.CENTER_RIGHT);
        Node chart = total.signum() == 0
                ? Ui.empty("No fees in this period", "Recorded membership fees will appear here.")
                : DashboardCharts.collectionsChart(months, YearMonth.from(shell.today()), animate);
        StackPane chartFrame = new StackPane(chart);
        chartFrame.prefHeightProperty().bind(Bindings.max(134, Bindings.min(265, viewport.heightProperty().subtract(540))));
        chartFrame.setMinHeight(134);
        return Ui.panel("chart-panel", 10, Ui.row(8, heading, Ui.space(), amount), chartFrame);
    }

    private static VBox breakdown(Shell shell, GymOverview view, boolean animate) {
        List<Membership.Status> statuses = List.of(ACTIVE, EXPIRING, EXPIRED, UPCOMING, NONE);
        long total = shell.data().members().size();
        long active = view.count(ACTIVE);
        long expiring = view.count(EXPIRING);
        long other = view.count(EXPIRED) + view.count(UPCOMING);

        Pane gauge = DashboardCharts.concentricStatusGauge(total, active, expiring, other, animate);
        gauge.setMinSize(144, 144);
        gauge.setPrefSize(148, 148);
        gauge.setMaxSize(156, 156);

        VBox legend = new VBox(6);
        legend.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(legend, Priority.ALWAYS);

        for (Membership.Status status : statuses) {
            long count = view.count(status);
            long pct = total == 0 ? 0 : Math.round(count * 100.0 / total);
            String style = RecordPages.statusColor(status);

            Region dot = new Region();
            dot.getStyleClass().addAll("status-dot", style);

            Label name = Ui.label(status.toString(), "legend-label");
            name.setMinWidth(Region.USE_PREF_SIZE);
            Label pctLbl = Ui.label(pct + "%", "muted");
            pctLbl.setMinWidth(Region.USE_PREF_SIZE);
            Label countLbl = Ui.label(Long.toString(count), "legend-value");
            countLbl.setMinWidth(22);
            HBox row = Ui.row(7, dot, name, Ui.space(), pctLbl, countLbl);
            row.getStyleClass().add("legend-row");
            row.setCursor(javafx.scene.Cursor.HAND);
            row.setOnMouseClicked(e -> shell.showMembers(status.toString()));
            legend.getChildren().add(row);
        }

        HBox body = Ui.row(12, gauge, legend);
        body.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(body, Priority.ALWAYS);

        Button dirBtn = Ui.button("Directory", Glyph.ARROW_UP_RIGHT, "text-button",
                () -> shell.navigate(Shell.Section.MEMBERS));
        return Ui.panel("breakdown-panel", 10,
                Ui.row(8, new VBox(2, Ui.label("Member status", "section-title"),
                        Ui.label("Click a status to filter directory", "muted")), Ui.space(), dirBtn),
                body);
    }

    private static VBox activity(Shell shell, GymOverview view) {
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
            row.getStyleClass().addAll("dashboard-list-row", "clickable-list-row");
            row.setOnMouseClicked(e -> {
                switch (event.kind()) {
                    case MEMBER -> shell.navigate(Shell.Section.MEMBERS);
                    case TRAINER -> shell.navigate(Shell.Section.TRAINERS);
                    case MEMBERSHIP -> shell.navigate(Shell.Section.MEMBERSHIPS);
                    case PAYMENT -> shell.navigate(Shell.Section.PAYMENTS);
                }
            });
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("Registrations, allocations and payments will appear here.", "empty-line"));
        }
        long activePct = shell.data().members().isEmpty() ? 0
                : Math.round((view.count(ACTIVE) + view.count(EXPIRING)) * 100.0 / shell.data().members().size());
        Label ratePill = Ui.label(activePct + "% active", "kpi-pill");
        ratePill.getStyleClass().add("pill-lime");
        return Ui.panel("feed-panel", 8, Ui.row(9, Ui.label("Recent activity", "section-title"),
                Ui.space(), ratePill, Glyph.ACTIVITY.draw(16)), items);
    }

    private static VBox expiring(Shell shell, GymOverview view) {
        Label title = Ui.label("Upcoming renewals", "section-title");
        List<Membership> memberships = view.expiring();
        VBox items = new VBox(2);
        for (Membership membership : memberships.stream().limit(3).toList()) {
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

            HBox row = Ui.row(8, words, Ui.space(), remaining, actions);
            row.getStyleClass().addAll("dashboard-list-row", "clickable-list-row");
            row.setOnMouseClicked(e -> {
                if (e.getTarget() instanceof Node n && isInsideButton(n)) return;
                shell.forms().membershipDetails(membership, view);
            });
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("No active subscriptions expire within seven days.", "empty-line"));
        }
        Button viewAll = Ui.button("View " + memberships.size(), Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        return Ui.panel("feed-panel", 8, Ui.row(8, title, Ui.space(), viewAll), items);
    }

    private static boolean isInsideButton(Node node) {
        Node cur = node;
        while (cur != null) {
            if (cur instanceof Button) return true;
            cur = cur.getParent();
        }
        return false;
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }
}
