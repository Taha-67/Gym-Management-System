package in.ironline.ui;

import in.ironline.model.Activity;
import in.ironline.model.Membership;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static in.ironline.model.Membership.Status.*;
import static in.ironline.service.Formats.money;

final class Dashboard {
    private Dashboard() {}

    static Node build(Shell shell, GymOverview view) {
        String date = shell.today().format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Formats.INDIA));
        HBox dateLabel = Ui.row(8, Glyph.PLANS.draw(), Ui.label(date, "emphasis"));
        dateLabel.getStyleClass().add("dashboard-date");
        dateLabel.setMaxHeight(34);
        ScrollPane scroll = new ScrollPane();
        VBox content = new VBox(12,
                RecordPages.header("Gym overview", "Membership, trainer allocation and fee activity at a glance.", dateLabel),
                metrics(shell, view),
                split(65, collections(view, shell, scroll), breakdown(shell, view)),
                split(54, activity(shell), expiring(shell, view)));
        content.getStyleClass().add("dashboard-page");
        scroll.setContent(content);
        scroll.getStyleClass().add("dashboard-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPannable(false);
        return scroll;
    }

    private static Node metrics(Shell shell, GymOverview view) {
        GridPane band = new GridPane();
        band.getStyleClass().add("metric-band");
        List<Node> metrics = List.of(
                metric("Total members", String.valueOf(shell.data().members().size()), "In the directory", Glyph.MEMBERS, ""),
                metric("Active memberships", String.valueOf(view.count(ACTIVE) + view.count(EXPIRING)), "Includes expiring", Glyph.CHECK, "metric-positive"),
                metric("Expiring soon", String.valueOf(view.count(EXPIRING)), "Within 7 days", Glyph.CLOCK, "metric-warning"),
                metric("Trainers", String.valueOf(shell.data().trainers().size()), "In the roster", Glyph.TRAINERS, ""),
                metric("Recorded revenue", money(view.revenue()), "All-time fees", Glyph.PAYMENTS, "metric-positive"));
        for (int index = 0; index < metrics.size(); index++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / metrics.size());
            band.getColumnConstraints().add(column);
            band.add(metrics.get(index), index, 0);
        }
        return band;
    }

    private static VBox metric(String title, String value, String note, Glyph icon, String style) {
        Label amount = Ui.label(value, "metric-value");
        if (!style.isBlank()) amount.getStyleClass().add(style);
        amount.setTooltip(new Tooltip(value));
        HBox head = Ui.row(5, Ui.label(title, "metric-label"), Ui.space(), icon.draw());
        head.getStyleClass().add("metric-heading");
        VBox tile = new VBox(5, head, amount, Ui.label(note, "metric-note"));
        tile.setMinWidth(0);
        tile.getStyleClass().add("metric-tile");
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

    private static VBox collections(GymOverview view, Shell shell, ScrollPane viewport) {
        Map<YearMonth, BigDecimal> months = view.monthlyRevenue(6);
        BigDecimal total = months.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        VBox heading = new VBox(3, Ui.label("Fee collections", "section-title"),
                Ui.label("Last six months · by payment date", "muted"));
        VBox amount = new VBox(2, Ui.label(money(total), "chart-total"), Ui.label("Period total", "muted"));
        amount.setAlignment(Pos.CENTER_RIGHT);
        Node chart = total.signum() == 0
                ? Ui.empty("No fees in this period", "Recorded membership fees will appear here.")
                : chart(months, YearMonth.from(shell.today()));
        StackPane chartFrame = new StackPane(chart);
        chartFrame.prefHeightProperty().bind(Bindings.max(137, Bindings.min(302, viewport.heightProperty().subtract(510))));
        chartFrame.setMinHeight(137);
        return Ui.panel("chart-panel", 10, Ui.row(8, heading, Ui.space(), amount), chartFrame);
    }

    private static BarChart<String, Number> chart(Map<YearMonth, BigDecimal> months, YearMonth current) {
        double largest = months.values().stream().mapToDouble(BigDecimal::doubleValue).max().orElse(1);
        double base = Math.pow(10, Math.floor(Math.log10(largest / 3)));
        double tick = base;
        for (double factor : new double[]{1, 2, 2.5, 5, 10}) {
            tick = factor * base;
            if (tick >= largest / 3) break;
        }
        NumberAxis values = new NumberAxis(0, Math.ceil(largest / tick) * tick, tick);
        values.setMinorTickVisible(false);
        values.setTickMarkVisible(false);
        values.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number value) {
                double number = value.doubleValue();
                if (number >= 100_000) return BigDecimal.valueOf(number / 100_000).stripTrailingZeros().toPlainString() + "L";
                if (number >= 1000) return BigDecimal.valueOf(number / 1000).stripTrailingZeros().toPlainString() + "k";
                return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
            }
            @Override public Number fromString(String value) { return 0; }
        });
        CategoryAxis categories = new CategoryAxis();
        categories.setTickMarkVisible(false);
        categories.setGapStartAndEnd(true);
        BarChart<String, Number> chart = new BarChart<>(categories, values);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setVerticalGridLinesVisible(false);
        chart.setAlternativeColumnFillVisible(false);
        chart.setAlternativeRowFillVisible(false);
        chart.setCategoryGap(17);
        chart.setBarGap(0);
        chart.setMinSize(0, 0);
        chart.setId("revenue-chart");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM", Formats.INDIA);
        List<String> dataLabels = new ArrayList<>();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        List<YearMonth> plottedMonths = new ArrayList<>(months.keySet());
        months.forEach((month, amount) -> {
            String label = month.format(formatter);
            String tooltip = label + "  " + money(amount);
            dataLabels.add(tooltip);
            series.getData().add(new XYChart.Data<>(label, amount));
        });
        chart.getData().add(series);
        for (int index = 0; index < plottedMonths.size(); index++) {
            Node bar = series.getData().get(index).getNode();
            bar.getStyleClass().add(plottedMonths.get(index).equals(current) ? "current-bar" : "previous-bar");
            Tooltip.install(bar, new Tooltip(dataLabels.get(index)));
        }
        chart.setAccessibleText("Fee collections in rupees. " + String.join(", ", dataLabels));
        return chart;
    }

    private static VBox breakdown(Shell shell, GymOverview view) {
        List<Membership.Status> statuses = List.of(ACTIVE, EXPIRING, EXPIRED, UPCOMING, NONE);
        long total = shell.data().members().size();
        HBox scale = new HBox(2);
        scale.getStyleClass().add("status-scale");
        GridPane labels = new GridPane();
        labels.setVgap(7);
        labels.setHgap(12);
        ColumnConstraints titles = new ColumnConstraints();
        titles.setHgrow(Priority.ALWAYS);
        labels.getColumnConstraints().add(titles);
        for (int index = 0; index < statuses.size(); index++) {
            Membership.Status status = statuses.get(index);
            long count = view.count(status);
            String style = RecordPages.statusColor(status);
            if (count > 0) {
                Region segment = new Region();
                segment.getStyleClass().addAll("status-segment", style);
                segment.prefWidthProperty().bind(scale.widthProperty()
                        .subtract(8).multiply((double) count / total));
                scale.getChildren().add(segment);
            }
            Region dot = new Region();
            dot.getStyleClass().addAll("status-dot", style);
            labels.addRow(index, Ui.row(8, dot, Ui.label(status.toString(), "legend-label")),
                    Ui.label(Long.toString(count), "legend-value"));
            RowConstraints row = new RowConstraints();
            row.setVgrow(Priority.ALWAYS);
            row.setValignment(javafx.geometry.VPos.CENTER);
            labels.getRowConstraints().add(row);
        }
        VBox.setVgrow(labels, Priority.ALWAYS);
        return Ui.panel("breakdown-panel", 10, new VBox(3, Ui.label("Member status", "section-title"),
                Ui.label("One status per registered member", "muted")), scale, labels);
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
            StackPane tile = new StackPane(icon.draw());
            tile.getStyleClass().addAll("event-icon", event.kind() == Activity.Kind.PAYMENT ? "event-accent" : "event-neutral");
            Label detail = Ui.label(event.detail(), "muted");
            detail.setTooltip(new Tooltip(event.detail()));
            VBox words = new VBox(2, Ui.label(event.title(), "item-title"), detail);
            words.setMinWidth(0);
            HBox row = Ui.row(9, tile, words, Ui.space(), Ui.label(stamp(shell, event.date()), "time-label"));
            row.getStyleClass().add("dashboard-list-row");
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("Registrations, allocations and payments will appear here.", "empty-line"));
        }
        return Ui.panel("feed-panel", 7, Ui.row(9, Ui.label("Recent activity", "section-title"),
                Ui.space(), Glyph.ACTIVITY.draw()), items);
    }

    private static VBox expiring(Shell shell, GymOverview view) {
        Label title = Ui.label("Upcoming renewals", "section-title");
        List<Membership> memberships = view.expiring();
        VBox items = new VBox();
        for (Membership membership : memberships.stream().limit(3).toList()) {
            String name = view.memberName(membership);
            long days = ChronoUnit.DAYS.between(shell.today(), membership.end());
            String time = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
            Label person = Ui.label(name, "item-title");
            person.setTooltip(new Tooltip(name));
            VBox words = new VBox(2, person, Ui.label(membership.planName(), "muted"));
            words.setMinWidth(0);
            Label remaining = Ui.label(time, "renewal-days");
            remaining.setTooltip(new Tooltip("Expires " + Formats.date(membership.end())));
            HBox row = Ui.row(8, words, Ui.space(), Ui.label(membership.end().format(Formats.SHORT_DATE), "time-label"), remaining);
            row.getStyleClass().add("dashboard-list-row");
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("No active subscriptions expire within seven days.", "empty-line"));
        }
        Button viewAll = Ui.button("View " + memberships.size(), Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        return Ui.panel("feed-panel", 6, Ui.row(8, title, Ui.space(), viewAll), items);
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }

}
