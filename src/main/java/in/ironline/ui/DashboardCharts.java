package in.ironline.ui;

import in.ironline.service.Formats;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class DashboardCharts {
    private DashboardCharts() {}

    private record Column(Rectangle ink, Label month, Label amount, BigDecimal value) {}

    static Pane collectionsChart(Map<YearMonth, BigDecimal> months, YearMonth current) {
        double peak = months.values().stream().mapToDouble(BigDecimal::doubleValue).max().orElse(1);
        double step = niceTick(peak);
        double ceiling = Math.max(step, Math.ceil(peak / step) * step);
        List<Column> columns = new ArrayList<>();
        List<Line> rules = new ArrayList<>();
        Pane chart = new Pane() {
            @Override protected void layoutChildren() {
                double bottom = snapPositionY(getHeight() - 22);
                double height = Math.max(1, bottom - 24);
                double slot = getWidth() / columns.size();
                for (int i = 0; i < rules.size(); i++) {
                    Line line = rules.get(i);
                    double y = snapPositionY(bottom - height * i / (rules.size() - 1)) + 0.5;
                    line.setStartY(y);
                    line.setEndY(y);
                    line.setEndX(getWidth());
                }
                for (int i = 0; i < columns.size(); i++) {
                    Column col = columns.get(i);
                    double center = slot * (i + 0.5);
                    double width = snapSizeX(Math.min(46, slot * 0.48));
                    double barHeight = snapSizeY(height * col.value.doubleValue() / ceiling);
                    col.ink.setX(snapPositionX(center - width / 2));
                    col.ink.setY(bottom - barHeight);
                    col.ink.setWidth(width);
                    col.ink.setHeight(barHeight);
                    centerLabel(col.month, center, bottom + 4);
                    centerLabel(col.amount, center, bottom - barHeight - col.amount.prefHeight(-1) - 3);
                }
            }

            private void centerLabel(Label label, double x, double y) {
                label.autosize();
                label.relocate(snapPositionX(x - label.getWidth() / 2), snapPositionY(y));
            }
        };
        chart.setMinSize(0, 106);
        chart.setId("revenue-chart");
        for (int i = 0; i < 3; i++) {
            Line line = new Line();
            line.getStyleClass().add("chart-rule");
            rules.add(line);
            chart.getChildren().add(line);
        }
        StringBuilder description = new StringBuilder("Monthly collections. ");
        months.forEach((month, amount) -> {
            boolean latest = month.equals(current);
            Rectangle ink = new Rectangle();
            ink.getStyleClass().addAll("collection-bar", latest ? "current-bar" : "previous-bar");
            String caption = month.format(DateTimeFormatter.ofPattern("MMM", Formats.INDIA));
            String fullAmount = Formats.money(amount);
            Label monthLabel = Ui.label(caption, latest ? "chart-axis-current" : "chart-axis-label");
            Label valueLabel = Ui.label(compactRupees(amount.doubleValue()), "chart-amount");
            Tooltip.install(ink, new Tooltip(caption + " · " + fullAmount));
            Tooltip.install(valueLabel, new Tooltip(fullAmount));
            columns.add(new Column(ink, monthLabel, valueLabel, amount));
            chart.getChildren().addAll(ink, monthLabel, valueLabel);
            description.append(month).append(" ").append(fullAmount).append(". ");
        });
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
            if (fillAmount >= 0.7) {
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

    private static double niceTick(double maxVal) {
        double safe = Math.max(1, maxVal);
        double base = Math.pow(10, Math.floor(Math.log10(safe / 3.0)));
        double tick = base;
        for (double factor : new double[]{1, 2, 2.5, 5, 10}) {
            tick = factor * base;
            if (tick >= safe / 3.0) break;
        }
        return tick;
    }

    private static String compactRupees(double number) {
        if (number >= 100_000) return BigDecimal.valueOf(number / 100_000).setScale(1, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "L";
        if (number >= 1000) return BigDecimal.valueOf(number / 1000).setScale(1, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "k";
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

}
