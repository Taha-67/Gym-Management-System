package in.ironline.ui;

import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.RevenueReport;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.YearMonth;
import java.util.List;
import java.util.function.Consumer;

import static in.ironline.service.Formats.money;

final class Revenue {
    enum Period {
        THREE("Last 3 months", 3), SIX("Last 6 months", 6),
        TWELVE("Last 12 months", 12), ALL("All history", 0);

        private final String label;
        private final int months;

        Period(String label, int months) {
            this.label = label;
            this.months = months;
        }

        RevenueReport.Range range(YearMonth current) {
            return new RevenueReport.Range(months == 0 ? null : current.minusMonths(months - 1L), current);
        }

        @Override public String toString() { return label; }
    }

    private Revenue() {}

    static VBox panel(Shell shell, GymOverview view, ScrollPane viewport) {
        var total = Ui.label(Formats.moneyTotals(view.revenueByCurrency(), Formats.activeSettings()), "headline-amount");
        total.setId("revenue-all-time");
        var selectedTotal = Ui.label("", "period-total");
        selectedTotal.setId("revenue-selected-total");
        VBox selected = new VBox(Ui.label("Selected period", "chart-period"), selectedTotal);
        selected.setAlignment(Pos.CENTER_RIGHT);
        selected.setMinWidth(Region.USE_PREF_SIZE);
        HBox heading = Ui.row(8, Glyph.CHART.draw(18), Ui.label("Revenue overview", "section-title"));
        HBox allTime = Ui.row(10, total, Ui.label("All-time net revenue", "chart-period"));
        ComboBox<Period> period = Ui.choice(List.of(Period.values()), "Revenue period", Period::toString);
        period.setId("revenue-period");
        period.setAccessibleText("Revenue period");
        period.setMaxWidth(Region.USE_PREF_SIZE);
        period.setValue(shell.revenuePeriod());
        Button expand = Ui.button("", Glyph.ARROW_UP_RIGHT, "revenue-expand",
                () -> shell.forms().revenueAnalysis(report(shell), YearMonth.from(shell.today())));
        expand.setId("expand-revenue");
        expand.setAccessibleText("Expand revenue analysis");
        expand.setTooltip(new javafx.scene.control.Tooltip("Expand revenue analysis"));
        StackPane plot = new StackPane();
        plot.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(106 + (viewport.getHeight() - 655) * .48, 106, 190), viewport.heightProperty()));
        VBox.setVgrow(plot, Priority.ALWAYS);
        Consumer<Period> update = value -> {
            shell.revenuePeriod(value);
            RevenueReport report = report(shell);
            String amount = Formats.moneyTotals(report.totalsByCurrency(), Formats.activeSettings());
            selectedTotal.setText(report.totalsByCurrency().equals(view.revenueByCurrency()) ? "Matches all-time" : amount);
            selectedTotal.setAccessibleText("Selected period total, " + amount);
            selected.setVisible(value != Period.ALL);
            selected.setManaged(value != Period.ALL);
            plot.getChildren().setAll(chart(report, YearMonth.from(shell.today()), shell.forms()::monthRevenue));
        };
        period.valueProperty().addListener((ignored, before, value) -> {
            if (value != null) update.accept(value);
        });
        update.accept(shell.revenuePeriod());
        HBox toolbar = Ui.row(9, new VBox(1, heading, allTime), Ui.space(), selected, period, expand);
        VBox panel = Ui.panel("chart-panel", 7, toolbar, plot);
        panel.setId("dashboard-revenue-chart");
        panel.setMinWidth(0);
        return panel;
    }

    private static RevenueReport report(Shell shell) {
        YearMonth current = YearMonth.from(shell.today());
        return RevenueReport.calculate(shell.revenuePeriod().range(current), shell.data().payments());
    }

    static Node chart(RevenueReport report, YearMonth current, Consumer<RevenueReport.Month> openMonth) {
        if (report.paymentCount() == 0) return Ui.empty("No payments in this period", "Choose another period to view collections.");
        Region chart = DashboardCharts.collectionsChart(report.months(), current, openMonth);
        if (report.months().size() <= 12) return chart;
        ScrollPane scroller = new ScrollPane(chart);
        scroller.setFitToHeight(true);
        scroller.setFitToWidth(true);
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroller.setHvalue(1);
        scroller.getStyleClass().add("revenue-scroll");
        Ui.keepViewportLive(scroller);
        return scroller;
    }
}
