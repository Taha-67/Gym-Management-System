package in.ironline.ui;

import in.ironline.service.Formats;
import in.ironline.service.RevenueReport;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.layout.*;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class DashboardCharts {
    private DashboardCharts() {}

    private record Column(Rectangle track, Rectangle ink, Label month, Label amount, BigDecimal value, Button inspect) {}

    static Pane collectionsChart(List<RevenueReport.Month> months, YearMonth current,
                                 Consumer<RevenueReport.Month> openMonth) {
        String currency = Formats.activeSettings().currencyCode();
        var values = months.stream().map(month -> month.totalsByCurrency()
                .getOrDefault(currency, BigDecimal.ZERO)).toList();
        double peak = values.stream().mapToDouble(BigDecimal::doubleValue).max().orElse(0);
        double low = values.stream().mapToDouble(BigDecimal::doubleValue).min().orElse(0);
        double floor = low < 0 ? -chartCeiling(-low) : 0;
        double ceiling = peak > 0 ? chartCeiling(peak) : (floor < 0 ? 0 : 1);
        double span = ceiling - floor;
        int intervals = 5;
        List<Column> columns = new ArrayList<>();
        List<Label> ticks = new ArrayList<>();
        List<Line> rules = new ArrayList<>();
        Label callout = Ui.label("", "chart-callout");
        callout.setMouseTransparent(true);
        callout.setVisible(false);
        Pane chart = new Pane() {
            @Override protected void layoutChildren() {
                double bottom = snapPositionY(getHeight() - 18);
                double height = Math.max(1, bottom - 7);
                double gutter = floor < 0 ? 48 : 31;
                double zero = snapPositionY(bottom + height * floor / span);
                double slot = (getWidth() - gutter) / columns.size();
                Column inspected = columns.stream().filter(c -> c.inspect.isHover()).findFirst()
                        .orElseGet(() -> columns.stream().filter(c -> c.inspect.isFocused()).findFirst().orElse(null));
                callout.setVisible(inspected != null);
                for (int i = 0; i < rules.size(); i++) {
                    Line line = rules.get(i);
                    double y = snapPositionY(bottom - height * i / (rules.size() - 1)) + 0.5;
                    line.setStartX(gutter);
                    Label tick = ticks.get(i);
                    tick.autosize();
                    tick.relocate(gutter - tick.getWidth() - 6, y - tick.getHeight() / 2);
                    line.setStartY(y);
                    line.setEndY(y);
                    line.setEndX(getWidth());
                }
                for (int i = 0; i < columns.size(); i++) {
                    Column col = columns.get(i);
                    double center = gutter + slot * (i + 0.5);
                    double width = snapSizeX(Math.min(47, slot * 0.58));
                    double end = snapPositionY(bottom - height * (col.value.doubleValue() - floor) / span);
                    double barHeight = Math.abs(zero - end);
                    col.ink.setX(snapPositionX(center - width / 2));
                    col.ink.setY(Math.min(zero, end));
                    col.ink.setWidth(width);
                    col.ink.setHeight(barHeight);
                    col.track.setX(col.ink.getX());
                    col.track.setY(bottom - height);
                    col.track.setWidth(width);
                    col.track.setHeight(height);
                    centerLabel(col.month, center, bottom + 4);
                    col.amount.setVisible(slot >= 48 || col == inspected);
                    centerLabel(col.amount, center, Math.max(0, Math.min(zero, end) - col.amount.prefHeight(-1) - 3));
                    col.inspect.resizeRelocate(gutter + slot * i, 0, slot, getHeight());
                    col.ink.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("inspected"), col == inspected);
                    if (col == inspected) {
                        callout.setText(col.inspect.getAccessibleText());
                        callout.autosize();
                        double x = Math.max(0, Math.min(center - callout.getWidth() / 2, getWidth() - callout.getWidth()));
                        callout.relocate(snapPositionX(x), 0);
                    }
                }
            }

            private void centerLabel(Label label, double x, double y) {
                label.autosize();
                label.relocate(snapPositionX(x - label.getWidth() / 2), snapPositionY(y));
            }
        };
        chart.setMinSize(months.size() > 12 ? 31 + months.size() * 58.0 : 0, 106);
        chart.setPrefHeight(128);
        chart.setId("revenue-chart");
        for (int i = 0; i <= intervals; i++) {
            Line line = new Line();
            line.getStyleClass().add("chart-rule");
            rules.add(line);
            Label tick = Ui.label(Formats.compactMoney(floor + span * i / intervals), "chart-axis-label");
            ticks.add(tick);
            chart.getChildren().addAll(line, tick);
        }
        StringBuilder description = new StringBuilder("Monthly net collections chart in " + currency + ". ");
        months.forEach(bucket -> {
            YearMonth month = bucket.month();
            BigDecimal amount = bucket.totalsByCurrency().getOrDefault(currency, BigDecimal.ZERO);
            boolean latest = month.equals(current);
            Rectangle ink = new Rectangle();
            Rectangle track = new Rectangle();
            track.getStyleClass().add("collection-track");
            track.setArcWidth(8);
            track.setArcHeight(8);
            ink.setArcWidth(10);
            ink.setArcHeight(10);
            ink.getStyleClass().addAll("collection-bar", latest ? "current-bar" : "previous-bar");
            if (amount.signum() < 0) ink.getStyleClass().add("adjustment-bar");
            String caption = Formats.shortMonth(month, months.size() > 12, Formats.activeSettings());
            String exactMonth = Formats.fullMonthYear(month);
            String fullAmount = Formats.moneyTotals(bucket.totalsByCurrency(), Formats.activeSettings());
            Label monthLabel = Ui.label(caption, latest ? "chart-axis-current" : "chart-axis-label");
            Label valueLabel = Ui.label(Formats.compactMoney(amount.doubleValue()), "chart-amount");
            Button inspect = new Button();
            inspect.getStyleClass().add("chart-hit");
            int count = bucket.payments().size();
            inspect.setAccessibleText(exactMonth + " · " + fullAmount + " · " + count + (count == 1 ? " payment" : " payments"));
            inspect.setId("month-" + month);
            inspect.hoverProperty().addListener((obs, old, active) -> chart.requestLayout());
            inspect.focusedProperty().addListener((obs, old, active) -> chart.requestLayout());
            inspect.setOnAction(e -> openMonth.accept(bucket));
            columns.add(new Column(track, ink, monthLabel, valueLabel, amount, inspect));
            chart.getChildren().addAll(track, ink, monthLabel, valueLabel, inspect);
            description.append(month).append(" ").append(fullAmount).append(". ");
        });
        chart.getChildren().add(callout);
        chart.getChildren().forEach(node -> node.setManaged(false));
        chart.setAccessibleText(description.toString());
        return chart;
    }

    static HBox segmentedBar(int filled, int total, int segments) {
        HBox bar = new HBox(4);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMaxWidth(Double.MAX_VALUE);
        double ratio = total <= 0 ? 0 : Math.min(1.0, (double) filled / total);
        double exact = ratio * segments;
        for (int i = 0; i < segments; i++) {
            Region seg = new Region();
            seg.setMinHeight(7);
            seg.setPrefHeight(7);
            seg.setMaxHeight(7);
            HBox.setHgrow(seg, Priority.ALWAYS);
            double fillAmount = Math.max(0, Math.min(1, exact - i));
            if (fillAmount >= 0.85) {
                seg.getStyleClass().add("cap-segment-filled");
            } else if (fillAmount > 0.15) {
                seg.getStyleClass().add("cap-segment-partial");
            } else {
                seg.getStyleClass().add("cap-segment-empty");
            }
            bar.getChildren().add(seg);
        }
        return bar;
    }

    private static double chartCeiling(double peak) {
        double base = Math.pow(10, Math.floor(Math.log10(Math.max(1, peak))));
        return Math.ceil(peak / base) * base;
    }

}
