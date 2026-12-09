package in.ironline.ui;

import in.ironline.model.Membership;
import in.ironline.service.Formats;
import javafx.animation.*;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.*;
import javafx.util.Duration;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class DashboardCharts {
    private static final Interpolator EASE_OUT = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

    private DashboardCharts() {}

    /**
     * Reference-inspired capsule bar chart with full-height background tracks,
     * luminous gradient pills, hover readout, and smooth grow-up entrance animation.
     */
    static Node collectionsChart(Map<YearMonth, BigDecimal> months, YearMonth current, boolean animate) {
        Pane root = new Pane();
        root.setId("revenue-chart");
        root.getStyleClass().add("capsule-chart");
        root.setMinSize(0, 145);

        double maxVal = months.values().stream().mapToDouble(BigDecimal::doubleValue).max().orElse(1);
        double niceStep = niceTick(maxVal);
        double ceiling = Math.max(niceStep * 3, Math.ceil(maxVal / niceStep) * niceStep);

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM", Formats.INDIA);
        List<MonthBar> bars = new ArrayList<>();
        months.forEach((ym, amount) -> bars.add(new MonthBar(
                ym.format(fmt),
                amount,
                ym.equals(current),
                ym.format(fmt) + "  ·  " + Formats.money(amount)
        )));

        int gridCount = 3;
        List<Line> gridLines = new ArrayList<>();
        List<Label> yLabels = new ArrayList<>();
        for (int i = 0; i <= gridCount; i++) {
            Line line = new Line();
            line.setStroke(Color.rgb(255, 255, 255, i == 0 ? 0.12 : 0.06));
            if (i > 0) line.getStrokeDashArray().setAll(3.0, 5.0);
            line.setMouseTransparent(true);
            gridLines.add(line);
            root.getChildren().add(line);

            double val = (ceiling / gridCount) * i;
            Label yLbl = Ui.label(compactRupees(val), "chart-axis-label");
            yLbl.setMouseTransparent(true);
            yLabels.add(yLbl);
            root.getChildren().add(yLbl);
        }

        List<Rectangle> tracks = new ArrayList<>();
        List<Rectangle> pills = new ArrayList<>();
        List<Label> xLabels = new ArrayList<>();
        List<DoubleProperty> progressProps = new ArrayList<>();

        Label hoverCallout = Ui.label("", "chart-hover-pill");
        hoverCallout.setVisible(false);
        hoverCallout.setMouseTransparent(true);

        for (int i = 0; i < bars.size(); i++) {
            MonthBar bar = bars.get(i);
            Rectangle track = new Rectangle();
            track.setFill(Color.rgb(255, 255, 255, 0.042));
            track.setMouseTransparent(true);
            tracks.add(track);

            Rectangle pill = new Rectangle();
            pill.getStyleClass().addAll("chart-capsule", bar.current ? "current-bar" : "previous-bar");
            pill.setFill(bar.current ? limeGradient() : silverGradient());
            if (bar.current) {
                pill.setEffect(new javafx.scene.effect.DropShadow(14, Color.rgb(196, 236, 74, 0.32)));
            }
            Tooltip.install(pill, new Tooltip(bar.tooltip));
            pills.add(pill);

            Label xLbl = Ui.label(bar.label, bar.current ? "chart-axis-current" : "chart-axis-label");
            xLbl.setAlignment(Pos.CENTER);
            xLabels.add(xLbl);

            DoubleProperty prog = new SimpleDoubleProperty(animate ? 0.0 : 1.0);
            progressProps.add(prog);

            final int idx = i;
            Region hitZone = new Region();
            hitZone.setCursor(javafx.scene.Cursor.HAND);
            hitZone.setOnMouseEntered(e -> {
                pill.setFill(bar.current ? limeHoverGradient() : silverHoverGradient());
                hoverCallout.setText(bar.tooltip);
                hoverCallout.setVisible(true);
                hoverCallout.applyCss();
                hoverCallout.autosize();
                double cx = track.getX() + track.getWidth() / 2.0 - hoverCallout.getWidth() / 2.0;
                double cy = Math.max(2, pill.getY() - hoverCallout.getHeight() - 6);
                hoverCallout.relocate(Math.max(4, Math.min(root.getWidth() - hoverCallout.getWidth() - 4, cx)), cy);
                hoverCallout.toFront();
            });
            hitZone.setOnMouseExited(e -> {
                pill.setFill(bar.current ? limeGradient() : silverGradient());
                hoverCallout.setVisible(false);
            });
            Tooltip.install(hitZone, new Tooltip(bar.tooltip));

            root.getChildren().addAll(track, pill, xLbl, hitZone);

            // Store hitZone in userData for layout
            pill.setUserData(hitZone);

            prog.addListener((obs, o, n) -> layoutBars(root, ceiling, gridLines, yLabels, tracks, pills, xLabels, bars, progressProps));
            if (animate) {
                Timeline tl = new Timeline(
                        new KeyFrame(Duration.ZERO, new KeyValue(prog, 0.0)),
                        new KeyFrame(Duration.millis(480), new KeyValue(prog, 1.0, EASE_OUT))
                );
                tl.setDelay(Duration.millis(60 + idx * 45L));
                tl.play();
            }
        }
        root.getChildren().add(hoverCallout);

        Runnable relayout = () -> layoutBars(root, ceiling, gridLines, yLabels, tracks, pills, xLabels, bars, progressProps);
        root.widthProperty().addListener((obs, o, n) -> relayout.run());
        root.heightProperty().addListener((obs, o, n) -> relayout.run());

        StringBuilder accessible = new StringBuilder("Fee collections in rupees. ");
        for (MonthBar b : bars) accessible.append(b.tooltip).append(", ");
        root.setAccessibleText(accessible.toString());
        return root;
    }

    private static void layoutBars(Pane root, double ceiling, List<Line> gridLines, List<Label> yLabels,
                                   List<Rectangle> tracks, List<Rectangle> pills, List<Label> xLabels,
                                   List<MonthBar> bars, List<DoubleProperty> progressProps) {
        double w = root.getWidth();
        double h = root.getHeight();
        if (w <= 20 || h <= 40) return;

        double leftPad = 38;
        double rightPad = 8;
        double topPad = 14;
        double bottomPad = 24;
        double plotW = Math.max(20, w - leftPad - rightPad);
        double plotH = Math.max(20, h - topPad - bottomPad);

        int gridCount = gridLines.size() - 1;
        for (int i = 0; i <= gridCount; i++) {
            double y = topPad + plotH * (1.0 - (double) i / gridCount);
            Line line = gridLines.get(i);
            line.setStartX(leftPad);
            line.setEndX(w - rightPad);
            line.setStartY(y);
            line.setEndY(y);

            Label lbl = yLabels.get(i);
            lbl.autosize();
            lbl.relocate(Math.max(0, leftPad - lbl.getWidth() - 8), y - lbl.getHeight() / 2.0);
        }

        int n = bars.size();
        double slotW = plotW / Math.max(1, n);
        double barW = Math.max(14, Math.min(28, slotW * 0.42));

        for (int i = 0; i < n; i++) {
            double centerX = leftPad + slotW * (i + 0.5);
            double x = centerX - barW / 2.0;

            Rectangle track = tracks.get(i);
            track.setX(x);
            track.setY(topPad);
            track.setWidth(barW);
            track.setHeight(plotH);
            track.setArcWidth(barW);
            track.setArcHeight(barW);

            double val = bars.get(i).amount.doubleValue();
            double ratio = ceiling <= 0 ? 0 : Math.min(1.0, val / ceiling);
            double p = progressProps.get(i).get();
            double targetH = val > 0 ? Math.max(barW * 0.72, plotH * ratio) : 0;
            double drawnH = targetH * p;

            Rectangle pill = pills.get(i);
            pill.setX(x);
            pill.setY(topPad + plotH - drawnH);
            pill.setWidth(barW);
            pill.setHeight(drawnH);
            pill.setArcWidth(barW);
            pill.setArcHeight(barW);
            pill.setVisible(drawnH > 0.5);

            if (pill.getUserData() instanceof Region hit) {
                hit.resizeRelocate(centerX - slotW * 0.42, topPad, slotW * 0.84, plotH + bottomPad);
            }

            Label xLbl = xLabels.get(i);
            xLbl.autosize();
            xLbl.relocate(centerX - xLbl.getWidth() / 2.0, topPad + plotH + 6);
        }
    }

    /**
     * Concentric rounded-cap ring gauge inspired by the Crop Mix visual in the reference.
     */
    static Pane concentricStatusGauge(long total, long active, long expiring, long other, boolean animate) {
        Pane gauge = new Pane();
        gauge.setMinSize(156, 156);
        gauge.setPrefSize(172, 172);
        gauge.setMaxSize(184, 184);

        double[] ratios = {
                total == 0 ? 0 : (double) active / total,
                total == 0 ? 0 : (double) expiring / total,
                total == 0 ? 0 : (double) other / total
        };
        Color[] colors = {
                Color.web("#C4EC4A"),
                Color.web("#EBB54B"),
                Color.web("#7EB3DF")
        };

        List<Arc> tracks = new ArrayList<>();
        List<Arc> fills = new ArrayList<>();
        double stroke = 8.5;

        for (int i = 0; i < 3; i++) {
            Arc track = new Arc();
            track.setType(ArcType.OPEN);
            track.setFill(Color.TRANSPARENT);
            track.setStroke(Color.rgb(255, 255, 255, 0.065));
            track.setStrokeWidth(stroke);
            track.setStrokeLineCap(StrokeLineCap.ROUND);
            track.setStartAngle(125);
            track.setLength(-290);
            tracks.add(track);

            Arc fill = new Arc();
            fill.setType(ArcType.OPEN);
            fill.setFill(Color.TRANSPARENT);
            fill.setStroke(colors[i]);
            fill.setStrokeWidth(stroke);
            fill.setStrokeLineCap(StrokeLineCap.ROUND);
            fill.setStartAngle(125);
            double targetAngle = ratios[i] <= 0 ? 0 : -Math.max(12, 290 * ratios[i]);
            fill.setLength(animate ? 0 : targetAngle);
            fill.setVisible(ratios[i] > 0);
            fills.add(fill);

            gauge.getChildren().addAll(track, fill);

            if (animate && ratios[i] > 0) {
                Timeline tl = new Timeline(
                        new KeyFrame(Duration.ZERO, new KeyValue(fill.lengthProperty(), 0)),
                        new KeyFrame(Duration.millis(620), new KeyValue(fill.lengthProperty(), targetAngle, EASE_OUT))
                );
                tl.setDelay(Duration.millis(80 + i * 70L));
                tl.play();
            }
        }

        Label centerNum = Ui.label(Long.toString(total), "gauge-center-value");
        Label centerCap = Ui.label(total == 1 ? "MEMBER" : "MEMBERS", "gauge-center-label");
        VBox center = new VBox(0, centerNum, centerCap);
        center.setAlignment(Pos.CENTER);
        center.setMouseTransparent(true);
        gauge.getChildren().add(center);

        Runnable layout = () -> {
            double cx = gauge.getWidth() / 2.0;
            double cy = gauge.getHeight() / 2.0;
            double maxR = Math.min(cx, cy) - 10;
            for (int i = 0; i < 3; i++) {
                double r = Math.max(18, maxR - i * 15);
                for (Arc arc : new Arc[]{tracks.get(i), fills.get(i)}) {
                    arc.setCenterX(cx);
                    arc.setCenterY(cy);
                    arc.setRadiusX(r);
                    arc.setRadiusY(r);
                }
            }
            center.autosize();
            center.relocate(cx - center.getWidth() / 2.0, cy - center.getHeight() / 2.0);
        };
        gauge.widthProperty().addListener((o, a, b) -> layout.run());
        gauge.heightProperty().addListener((o, a, b) -> layout.run());

        return gauge;
    }

    /**
     * Compact horizontal segmented capsule gauge (inspired by "Zones irrigated 3/4" in reference).
     */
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

    /**
     * Smooth numeric count-up animation for KPI tiles.
     */
    static void animateCount(Label target, long endValue, boolean animate) {
        if (!animate || endValue <= 0) {
            target.setText(Long.toString(endValue));
            return;
        }
        target.setText("0");
        DoubleProperty val = new SimpleDoubleProperty(0);
        val.addListener((obs, o, n) -> target.setText(Long.toString(Math.round(n.doubleValue()))));
        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(val, 0)),
                new KeyFrame(Duration.millis(480), new KeyValue(val, endValue, EASE_OUT))
        );
        tl.play();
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
        if (number >= 100_000) return BigDecimal.valueOf(number / 100_000).stripTrailingZeros().toPlainString() + "L";
        if (number >= 1000) return BigDecimal.valueOf(number / 1000).stripTrailingZeros().toPlainString() + "k";
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

    private static LinearGradient limeGradient() {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#D6F866")),
                new Stop(1, Color.web("#9AD02B")));
    }

    private static LinearGradient limeHoverGradient() {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#EEFFA8")),
                new Stop(1, Color.web("#B7E83C")));
    }

    private static LinearGradient silverGradient() {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#EEF3EE")),
                new Stop(0.65, Color.web("#8E9B91")),
                new Stop(1, Color.web("#4B574F")));
    }

    private static LinearGradient silverHoverGradient() {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#FFFFFF")),
                new Stop(0.65, Color.web("#B5C2B8")),
                new Stop(1, Color.web("#6D7B71")));
    }

    private record MonthBar(String label, BigDecimal amount, boolean current, String tooltip) {}
}
