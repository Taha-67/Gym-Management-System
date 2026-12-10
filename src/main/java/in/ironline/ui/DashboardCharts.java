package in.ironline.ui;

import in.ironline.service.Formats;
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
import java.util.Map;

final class DashboardCharts {
    private DashboardCharts() {}

    private record Column(Rectangle track, Rectangle ink, Label month, Label amount, BigDecimal value, Button inspect) {}

    static Pane collectionsChart(Map<YearMonth, BigDecimal> months, YearMonth current) {
        double peak = months.values().stream().mapToDouble(BigDecimal::doubleValue).max().orElse(1);
        double step = niceTick(peak);
        double ceiling = Math.max(step, Math.ceil(peak / step) * step);
        List<Column> columns = new ArrayList<>();
        List<Label> ticks = new ArrayList<>();
        List<Line> rules = new ArrayList<>();
        Label callout = Ui.label("", "chart-callout");
        callout.setMouseTransparent(true);
        callout.setVisible(false);
        Pane chart = new Pane() {
            @Override protected void layoutChildren() {
                double bottom = snapPositionY(getHeight() - 22);
                double height = Math.max(1, bottom - 24);
                double gutter = 37;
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
                    double width = snapSizeX(Math.min(60, slot * 0.60));
                    double barHeight = snapSizeY(height * col.value.doubleValue() / ceiling);
                    col.ink.setX(snapPositionX(center - width / 2));
                    col.ink.setY(bottom - barHeight);
                    col.ink.setWidth(width);
                    col.ink.setHeight(barHeight);
                    col.track.setX(col.ink.getX());
                    col.track.setY(bottom - height);
                    col.track.setWidth(width);
                    col.track.setHeight(height);
                    centerLabel(col.month, center, bottom + 4);
                    centerLabel(col.amount, center, bottom - barHeight - col.amount.prefHeight(-1) - 3);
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
        chart.setMinSize(0, 106);
        chart.setId("revenue-chart");
        for (int i = 0; i < 4; i++) {
            Line line = new Line();
            line.getStyleClass().add("chart-rule");
            rules.add(line);
            Label tick = Ui.label(compactRupees(ceiling * i / 3), "chart-axis-label");
            ticks.add(tick);
            chart.getChildren().addAll(line, tick);
        }
        StringBuilder description = new StringBuilder("Monthly collections. ");
        months.forEach((month, amount) -> {
            boolean latest = month.equals(current);
            Rectangle ink = new Rectangle();
            Rectangle track = new Rectangle();
            track.getStyleClass().add("collection-track");
            track.setArcWidth(8);
            track.setArcHeight(8);
            ink.setArcWidth(8);
            ink.setArcHeight(8);
            ink.getStyleClass().addAll("collection-bar", latest ? "current-bar" : "previous-bar");
            String caption = month.format(DateTimeFormatter.ofPattern("MMM", Formats.INDIA));
            String fullAmount = Formats.money(amount);
            Label monthLabel = Ui.label(caption, latest ? "chart-axis-current" : "chart-axis-label");
            Label valueLabel = Ui.label(compactRupees(amount.doubleValue()), "chart-amount");
            Button inspect = new Button();
            inspect.getStyleClass().add("chart-hit");
            inspect.setAccessibleText(caption + " · " + fullAmount);
            inspect.hoverProperty().addListener((obs, old, active) -> chart.requestLayout());
            inspect.focusedProperty().addListener((obs, old, active) -> chart.requestLayout());
            inspect.setOnAction(e -> inspect.requestFocus());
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
