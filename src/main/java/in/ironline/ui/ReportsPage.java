package in.ironline.ui;

import in.ironline.model.Payment;
import in.ironline.model.WorkspaceSettings;
import in.ironline.service.BusinessReports;
import in.ironline.service.BusinessReports.DateRange;
import in.ironline.service.BusinessReports.DateRangePreset;
import in.ironline.service.BusinessReports.MethodRow;
import in.ironline.service.BusinessReports.PlanRow;
import in.ironline.service.BusinessReports.RenewalRow;
import in.ironline.service.BusinessReports.ReportKind;
import in.ironline.service.BusinessReports.ReportSnapshot;
import in.ironline.service.Formats;
import in.ironline.service.PdfDocuments;
import in.ironline.service.Reports;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Dedicated business reporting page using the shared PageHero and Obsidian/Smoked Glass panels. */
final class ReportsPage {
    private final GymApp app;
    private final Shell shell;
    private DateRangePreset activePreset = DateRangePreset.LAST_6_MONTHS;
    private ReportKind activeKind = ReportKind.REVENUE;
    private LocalDate customFrom;
    private LocalDate customThrough;

    ReportsPage(GymApp app, Shell shell) {
        this.app = app;
        this.shell = shell;
    }

    void resetDefaults() {
        activePreset = DateRangePreset.LAST_6_MONTHS;
        activeKind = ReportKind.REVENUE;
        customFrom = null;
        customThrough = null;
    }

    Node build() {
        WorkspaceSettings settings = app.settings();
        LocalDate today = shell.today();
        if (customFrom == null) customFrom = today.minusMonths(5).withDayOfMonth(1);
        if (customThrough == null) customThrough = today;

        DateRange initialRange = resolveRange(today, settings);
        ReportSnapshot[] currentSnap = {BusinessReports.calculate(shell.data(), settings, initialRange, today)};

        Button pdfBtn = Ui.button("Export PDF", Glyph.PAYMENTS, "hero-action", () -> {});
        pdfBtn.setId("reports-export-pdf");
        Button csvBtn = Ui.button("Export CSV", Glyph.EXPORT, "hero-action", () -> {});
        csvBtn.setId("reports-export-csv");
        Button printBtn = Ui.button("Print", Glyph.PLANS, "hero-action", () -> {});
        printBtn.setId("reports-print");
        HBox heroActions = Ui.row(8, pdfBtn, csvBtn, printBtn);

        ScrollPane scroll = new ScrollPane();
        scroll.getStyleClass().add("dashboard-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox page = new VBox(8);
        scroll.setContent(page);
        Ui.keepViewportLive(scroll);
        page.setId("page-reports");
        page.getStyleClass().addAll("primary-page", "record-page");
        page.getChildren().add(new PageHero("Reports",
                "Revenue, memberships, renewals\nand tax-ready payment ledgers.",
                heroActions, scroll, page).section());

        // Date range filter strip + category tabs
        ComboBox<DateRangePreset> presetBox = Ui.choice(List.of(DateRangePreset.values()), "Date range", Object::toString);
        presetBox.setId("report-range-preset");
        presetBox.setPrefWidth(175);
        presetBox.setValue(activePreset);

        DatePicker fromPicker = Ui.date(initialRange.from() == null ? today.minusMonths(5).withDayOfMonth(1) : initialRange.from());
        fromPicker.setId("report-date-from");
        fromPicker.setPrefWidth(142);
        DatePicker throughPicker = Ui.date(initialRange.through());
        throughPicker.setId("report-date-through");
        throughPicker.setPrefWidth(142);
        Button applyDates = Ui.button("Apply", Glyph.CHECK, "secondary", () -> {});
        applyDates.setId("report-apply-dates");

        ToggleGroup tabsGroup = new ToggleGroup();
        FlowPane kindTabs = new FlowPane(4, 4);
        kindTabs.setAlignment(Pos.CENTER_LEFT);
        kindTabs.setPrefWrapLength(750);
        kindTabs.getStyleClass().add("view-tabs");
        kindTabs.setMaxWidth(Region.USE_PREF_SIZE);
        for (ReportKind kind : ReportKind.values()) {
            ToggleButton tab = new ToggleButton(kind.title());
            tab.setId("report-tab-" + kind.name().toLowerCase(Locale.ROOT));
            tab.getStyleClass().add("view-tab");
            tab.setToggleGroup(tabsGroup);
            if (kind == activeKind) tab.setSelected(true);
            tab.setUserData(kind);
            kindTabs.getChildren().add(tab);
        }

        // KPI metrics strip
        Label kpiRevenue = Ui.label("", "headline-amount");
        kpiRevenue.setId("report-kpi-revenue");
        Label kpiPayments = Ui.label("", "metric-label");
        Label kpiMembers = Ui.label("", "headline-amount");
        kpiMembers.setId("report-kpi-members");
        Label kpiMembersNote = Ui.label("", "metric-label");
        Label kpiUnpaid = Ui.label("", "headline-amount");
        kpiUnpaid.setId("report-kpi-unpaid");
        Label kpiUnpaidNote = Ui.label("", "metric-label");
        Label kpiRangeLbl = Ui.label("", "emphasis");
        kpiRangeLbl.setId("report-kpi-range");

        GridPane kpis = new GridPane();
        kpis.setHgap(10);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / 3.0);
            kpis.getColumnConstraints().add(cc);
        }
        kpis.addRow(0,
                kpiCard("COLLECTED IN RANGE", kpiRevenue, kpiPayments),
                kpiCard("CURRENT ACTIVE MEMBERS", kpiMembers, kpiMembersNote),
                kpiCard("CURRENT UNPAID EXPOSURE", kpiUnpaid, kpiUnpaidNote));

        StackPane tableHost = new StackPane();
        VBox.setVgrow(tableHost, Priority.ALWAYS);

        Runnable renderBody = () -> {
            ReportSnapshot snap = currentSnap[0];
            kpiRangeLbl.setText(snap.range().label());
            kpiRevenue.setText(Formats.moneyTotals(snap.collectedByCurrency(), settings));
            String avg = snap.averageTicketByCurrency().isEmpty() ? "—"
                    : Formats.moneyTotals(snap.averageTicketByCurrency(), settings);
            kpiPayments.setText(snap.paymentCount() + " payments · Avg " + avg);
            kpiMembers.setText((snap.activeMembers() + snap.expiringMembers()) + " / " + snap.totalMembers());
            kpiMembersNote.setText("As of " + Formats.date(snap.generatedOn(), settings) + ": "
                    + snap.expiringMembers() + " expiring · " + snap.expiredMembers() + " expired");
            kpiUnpaid.setText(Formats.moneyTotals(snap.unpaidByCurrency(), settings));
            kpiUnpaidNote.setText("All open unpaid: " + snap.unpaidSubscriptionsCount() + " · " + snap.renewalPipeline().size() + " in renewal queue");
            tableHost.getChildren().setAll(buildTable(snap, activeKind, settings));
        };

        Runnable recalculate = () -> {
            DateRange nextRange = resolveRange(today, settings);
            currentSnap[0] = BusinessReports.calculate(shell.data(), settings, nextRange, today);
            renderBody.run();
        };

        boolean[] suppressSync = {false};
        presetBox.valueProperty().addListener((obs, o, selected) -> {
            if (selected == null) return;
            activePreset = selected;
            if (selected != DateRangePreset.CUSTOM) {
                suppressSync[0] = true;
                DateRange r = DateRange.preset(selected, today, settings);
                fromPicker.setValue(r.from());
                throughPicker.setValue(r.through());
                suppressSync[0] = false;
                recalculate.run();
            }
        });

        applyDates.setOnAction(e -> {
            if (suppressSync[0]) return;
            try {
                LocalDate f = Ui.readDate(fromPicker);
                LocalDate t = Ui.readDate(throughPicker);
                if (t == null) t = today;
                DateRange.custom(f, t, null, settings);
                customFrom = f;
                customThrough = t;
                activePreset = DateRangePreset.CUSTOM;
                presetBox.setValue(DateRangePreset.CUSTOM);
                recalculate.run();
            } catch (Exception invalid) {
                shell.notice(invalid.getMessage() == null ? "Check the selected dates." : invalid.getMessage(), true);
            }
        });

        for (javafx.scene.Node n : kindTabs.getChildren()) {
            ToggleButton tb = (ToggleButton) n;
            tb.setOnAction(e -> {
                tb.setSelected(true);
                activeKind = (ReportKind) tb.getUserData();
                renderBody.run();
            });
        }

        pdfBtn.setOnAction(e -> {
            if (app.liveLocked()) return;
            ReportSnapshot snap = currentSnap[0];
            ReportKind kind = activeKind;
            boolean demo = app.demo();
            String fileName = "gymstack-" + kind.name().toLowerCase(Locale.ROOT) + "-report.pdf";
            shell.saveBinary(app.stage(), "Export PDF report", fileName,
                    new FileChooser.ExtensionFilter("PDF documents (*.pdf)", "*.pdf"),
                    () -> {
                        app.requireOwnerOperation();
                        byte[] bytes = PdfDocuments.reportPdf(snap, kind, settings, demo);
                        app.auditProtected("Report PDF exported", kind.title());
                        return bytes;
                    });
        });

        csvBtn.setOnAction(e -> {
            if (app.liveLocked()) return;
            ReportSnapshot snap = currentSnap[0];
            ReportKind kind = activeKind;
            String fileName = "gymstack-" + kind.name().toLowerCase(Locale.ROOT) + "-report.csv";
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Export report CSV");
            Path defaultDir = Path.of(System.getProperty("user.home", "."));
            if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
            chooser.setInitialFileName(fileName);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV spreadsheets (*.csv)", "*.csv"));
            File chosen = chooser.showSaveDialog(app.stage());
            if (chosen == null) return;
            app.run(() -> {
                app.requireOwnerOperation();
                Reports.write(chosen.toPath(), BusinessReports.toCsv(snap, kind, settings));
                app.auditProtected("Report CSV exported", kind.title());
                return chosen.getName();
            }, saved -> shell.notice("Saved " + saved, false), err -> shell.notice("Export failed. " + err, true));
        });

        printBtn.setOnAction(e -> {
            if (app.liveLocked()) return;
            try {
                app.requireOwnerOperation();
            } catch (Exception denied) {
                shell.notice(denied.getMessage(), true);
                return;
            }
            ReportSnapshot snap = currentSnap[0];
            VBox printable = new VBox(8);
            printable.getChildren().addAll(
                    Ui.label((settings.gymName().isBlank() ? "GymStack" : settings.gymName()) + " — " + activeKind.title(), "section-title"),
                    Ui.label("Period: " + snap.range().label() + " · Generated " + Formats.date(snap.generatedOn(), settings), "muted"),
                    Ui.label("Collected: " + Formats.moneyTotals(snap.collectedByCurrency(), settings)
                            + " (" + snap.paymentCount() + " payments) · Unpaid: " + Formats.moneyTotals(snap.unpaidByCurrency(), settings), "emphasis"));
            app.auditProtected("Report printed", activeKind.title());
            ReceiptPrinter.printNode(app.stage(), printable, activeKind.title(), shell);
        });

        FlowPane filterBar = new FlowPane(8, 8,
                reportField("Period", presetBox), reportField("From", fromPicker),
                reportField("To", throughPicker), applyDates, kpiRangeLbl);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("record-tools");

        renderBody.run();
        page.getChildren().addAll(kindTabs, filterBar, kpis, tableHost);
        return scroll;
    }

    private static HBox reportField(String title, Control field) {
        Label label = Ui.label(title, "muted");
        label.setLabelFor(field);
        return Ui.row(7, label, field);
    }

    private DateRange resolveRange(LocalDate today, WorkspaceSettings settings) {
        if (activePreset == DateRangePreset.CUSTOM) {
            return DateRange.custom(customFrom, customThrough, null, settings);
        }
        return DateRange.preset(activePreset, today, settings);
    }

    private static VBox kpiCard(String caption, Label headline, Label detail) {
        Label head = Ui.wrapped(caption, "status-heading");
        headline.setWrapText(true);
        detail.setWrapText(true);
        VBox box = Ui.panel("chart-panel", 2, head, headline, detail);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(0);
        return box;
    }

    private static Region buildTable(ReportSnapshot snap, ReportKind kind, WorkspaceSettings settings) {
        return switch (kind) {
            case REVENUE -> {
                RecordsTable<MethodRow> rows = new RecordsTable<>(snap.methodBreakdown(), "methods",
                        "No payments in period", "Adjust the date range to review collections by payment method.");
                rows.columns(
                        Ui.column("PAYMENT METHOD", 200, MethodRow::method, Object::toString, "primary-cell"),
                        Ui.column("PAYMENTS", 100, r -> Integer.toString(r.paymentCount()), s -> s, "numeric-cell"),
                        Ui.column("COUNT SHARE", 120, r -> String.format(Locale.ROOT, "%.1f%%", r.sharePercent()), s -> s, "numeric-cell"),
                        Ui.column("COLLECTED IN RANGE", 180, r -> r.totalsByCurrency().isEmpty()
                                ? Formats.money(BigDecimal.ZERO, settings.currencyCode(), settings)
                                : Formats.moneyTotals(r.totalsByCurrency(), settings), s -> s, "numeric-cell")
                );
                rows.mount(Ui.row(10, Ui.label("Collections by payment method (in selected range)", "section-title")), null);
                yield rows;
            }
            case MEMBERSHIPS -> {
                RecordsTable<PlanRow> rows = new RecordsTable<>(snap.planBreakdown(), "plans",
                        "No plans created", "Create a membership plan to track subscriber distribution and revenue.");
                rows.columns(
                        Ui.column("PLAN", 170, PlanRow::planName, s -> s, "primary-cell"),
                        Ui.column("TERM", 100, PlanRow::term, Object::toString, ""),
                        Ui.column("FEE", 100, r -> Formats.money(r.listedFee(), r.currencyCode(), settings), s -> s, "numeric-cell"),
                        Ui.column("STARTS IN RANGE", 105, r -> Long.toString(r.startsInRange()), s -> s, "numeric-cell"),
                        Ui.column("ACTIVE NOW", 90, r -> Long.toString(r.activeSubscribers()), s -> s, "numeric-cell"),
                        Ui.column("UNPAID NOW", 90, r -> Long.toString(r.unpaidCount()), s -> s, "numeric-cell"),
                        Ui.column("COLLECTED IN RANGE", 140, r -> r.collectedByCurrency().isEmpty()
                                ? Formats.money(BigDecimal.ZERO, r.currencyCode(), settings)
                                : Formats.moneyTotals(r.collectedByCurrency(), settings), s -> s, "numeric-cell")
                );
                rows.mount(Ui.row(10, Ui.label("Plan performance (range starts/collected vs current active/unpaid)", "section-title")), null);
                yield rows;
            }
            case RENEWALS -> {
                RecordsTable<RenewalRow> rows = new RecordsTable<>(snap.renewalPipeline(), "renewals",
                        "No pending renewals or unpaid subscriptions", "All current members have active paid terms.");
                rows.columns(
                        Ui.column("MEMBER", 160, RenewalRow::memberName, s -> s, "primary-cell"),
                        Ui.textColumn("PLAN", 125, RenewalRow::planName),
                        Ui.column("END DATE", 115, RenewalRow::endDate, d -> Formats.date(d, settings), ""),
                        Ui.chipColumn("STATUS", 110, RenewalRow::status, RecordPages::statusColor),
                        Ui.chipColumn("PAYMENT", 100, RenewalRow::paymentStatus,
                                p -> "Paid".equals(p) ? "chip-active" : "chip-expiring"),
                        Ui.column("BALANCE DUE", 110, r -> Formats.money(r.balance(), r.currencyCode(), settings), s -> s, "numeric-cell")
                );
                rows.mount(Ui.row(10, Ui.label("Current renewal & unpaid queue (as of today)", "section-title")), null);
                yield rows;
            }
            case LEDGER -> {
                RecordsTable<Payment> rows = new RecordsTable<>(snap.ledgerPayments(), "payments",
                        "No payments in period", "Adjust the date range or record a membership fee.");
                rows.columns(
                        Ui.column("RECEIPT", 140, Payment::receiptNumber, s -> s, "primary-cell"),
                        Ui.textColumn("MEMBER", 170, Payment::memberName),
                        Ui.textColumn("PLAN", 135, Payment::planName),
                        Ui.column("PAID ON", 120, Payment::paidOn, d -> Formats.date(d, settings), ""),
                        Ui.column("METHOD", 110, Payment::method, Object::toString, ""),
                        Ui.column("AMOUNT", 115, p -> Formats.money(p.amount(), p.currencyCode(), settings), s -> s, "numeric-cell")
                );
                rows.mount(Ui.row(10, Ui.label("Chronological payment & receipt ledger", "section-title")), null);
                yield rows;
            }
        };
    }
}
