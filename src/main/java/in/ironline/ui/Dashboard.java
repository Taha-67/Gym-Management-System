package in.ironline.ui;

import in.ironline.model.Activity;
import in.ironline.model.Membership;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static in.ironline.model.Membership.Status.*;

final class Dashboard {
    private static final int RENEWAL_ROWS = 5;

    private Dashboard() {}

    static Node build(Shell shell, GymOverview view) {
        ScrollPane scroll = new ScrollPane();
        VBox revenue = Revenue.panel(shell, view, scroll);
        StackPane hero = hero(shell, scroll);
        long withTrainer = shell.data().members().stream().filter(member -> view.trainer(member.trainerId()) != null).count();
        Node members = summary("Members", shell.data().members().size(), withTrainer + " with a trainer", Glyph.MEMBERS,
                () -> shell.showMembers("All statuses"));
        long assigned = shell.data().trainers().stream().filter(t -> !view.roster(t.id()).isEmpty()).count();
        long trainersCount = shell.data().trainers().size();
        Node trainers = summary("Trainers", trainersCount, assigned + " with assignments", Glyph.TRAINERS,
                () -> shell.navigate(Shell.Section.TRAINERS));
        Node memberships = membershipSummary(shell, view);
        GridPane metrics = new GridPane();
        metrics.setId("dashboard-metrics");
        metrics.setHgap(12);
        for (double share : new double[]{24, 24, 52}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(share);
            metrics.getColumnConstraints().add(column);
        }
        metrics.addRow(0, members, trainers, memberships);

        VBox left = new VBox(11, metrics, revenue);
        VBox renewal = expiring(shell, view);
        renewal.setId("renewal-queue");
        ColumnConstraints mainColumn = new ColumnConstraints();
        ColumnConstraints queueColumn = new ColumnConstraints();
        queueColumn.setPercentWidth(32);
        GridPane middle = new GridPane();
        middle.setId("dashboard-primary");
        middle.setHgap(12);
        middle.setVgap(11);
        middle.add(left, 0, 0);
        middle.getChildren().add(renewal);
        arrangeOverview(middle, renewal, mainColumn, queueColumn, false);
        scroll.widthProperty().addListener((observable, before, width) -> {
            boolean sideBySide = width.doubleValue() >= 1010;
            if (sideBySide != (before.doubleValue() >= 1010)) {
                arrangeOverview(middle, renewal, mainColumn, queueColumn, sideBySide);
            }
        });

        VBox content = new VBox(11, hero, middle, activity(shell, scroll));
        content.getStyleClass().add("dashboard-page");
        scroll.setContent(content);
        scroll.setId("page-overview");
        scroll.getStyleClass().add("dashboard-scroll");
        Ui.keepViewportLive(scroll);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return scroll;
    }

    private static void arrangeOverview(GridPane middle, VBox renewal, ColumnConstraints main,
                                        ColumnConstraints queue, boolean sideBySide) {
        main.setPercentWidth(sideBySide ? 68 : 100);
        middle.getColumnConstraints().setAll(sideBySide ? List.of(main, queue) : List.of(main));
        GridPane.setConstraints(renewal, sideBySide ? 1 : 0, sideBySide ? 0 : 1);
    }

    private static StackPane hero(Shell shell, ScrollPane scroll) {
        String date = shell.today().format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Formats.INDIA));
        javafx.scene.control.MenuButton actions = new javafx.scene.control.MenuButton("Quick actions");
        actions.setId("dashboard-actions");
        actions.getStyleClass().add("workspace-menu");
        actions.getItems().addAll(action("Register member", () -> shell.forms().member(null)),
                action("Add subscription", () -> shell.forms().membership(null)),
                action("Record fee", () -> shell.forms().payment(null)));
        HBox dateLine = Ui.row(8, Glyph.PLANS.draw(16), Ui.label(date, "overview-date"));
        Button schedule = Ui.button("", null, "overview-calendar", shell.forms()::dailySchedule);
        schedule.setId("dashboard-date");
        schedule.setAccessibleText(date + " · Open daily schedule");
        schedule.setTooltip(new Tooltip("Open daily schedule"));
        schedule.setGraphic(dateLine);
        VBox headerActions = new VBox(5, schedule, actions);
        headerActions.setAlignment(Pos.CENTER_RIGHT);
        HBox header = RecordPages.header("Gym overview", "Your gym at a glance.", headerActions);
        header.setFillHeight(false);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setId("dashboard-heading");
        StackPane hero = new StackPane(header);
        hero.setId("dashboard-hero");
        hero.getStyleClass().add("dashboard-hero");
        Rectangle rounded = new Rectangle();
        rounded.widthProperty().bind(hero.widthProperty());
        rounded.heightProperty().bind(hero.heightProperty());
        rounded.setArcWidth(26);
        rounded.setArcHeight(26);
        hero.setClip(rounded);
        hero.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(102 + (scroll.getHeight() - 650) * .43, 96, 175), scroll.heightProperty()));
        return hero;
    }

    private static javafx.scene.control.MenuItem action(String title, Runnable run) {
        var item = new javafx.scene.control.MenuItem(title);
        item.setOnAction(event -> run.run());
        return item;
    }

    private static Button summary(String title, long value, String note, Glyph icon, Runnable action) {
        Label detail = Ui.label(note, "summary-note");
        detail.setMinWidth(0);
        VBox body = new VBox(4, Ui.row(9, icon.draw(20), Ui.label(title, "metric-label")),
                Ui.label(Long.toString(value), "metric-value"), detail);
        body.setAlignment(Pos.CENTER_LEFT);
        Button button = Ui.button("", null, "summary-button", action);
        button.setGraphic(body);
        button.setMinWidth(0);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(title + ", " + value + ", " + note);
        return button;
    }

    private static HBox membershipSummary(Shell shell, GymOverview view) {
        long members = shell.data().members().size();
        Button summary = summary("Memberships", shell.data().memberships().size(), "Subscriptions", Glyph.LAYERS,
                () -> shell.showMemberships("All statuses"));
        summary.getStyleClass().add("membership-total");
        summary.setId("membership-summary");
        summary.setMinWidth(Region.USE_PREF_SIZE);

        VBox rows = new VBox(Ui.label("Member status", "status-heading"));
        rows.getStyleClass().add("membership-statuses");
        HBox.setHgrow(rows, Priority.ALWAYS);
        int countDigits = Long.toString(members).length();
        for (Membership.Status status : List.of(ACTIVE, EXPIRING, EXPIRED, UPCOMING, NONE)) {
            long count = view.count(status);
            long percentage = members == 0 ? 0 : Math.round(100.0 * count / members);
            Button row = Ui.button("", null, "status-link", () -> shell.showMembers(status.toString()));
            row.setId("membership-status-" + status.name().toLowerCase(Locale.ROOT));
            HBox entry = statusEntry(status, count, countDigits, percentage);
            fitGraphic(row, entry);
            row.setGraphic(entry);
            row.setAccessibleText(status + ", " + count + " members, " + percentage + "% of all members");
            row.setMinWidth(0);
            row.setMaxWidth(Double.MAX_VALUE);
            rows.getChildren().add(row);
        }
        HBox card = Ui.row(7, summary, rows);
        card.getStyleClass().addAll("panel", "membership-card");
        return card;
    }

    private static HBox statusEntry(Membership.Status status, long count, int countDigits, long percentage) {
        Circle dot = new Circle(3.5);
        dot.getStyleClass().add("status-dot-" + status.name().toLowerCase(Locale.ROOT));
        Label value = Ui.label(String.format(Locale.ROOT, "%" + countDigits + "d", count), "status-count");
        Label share = Ui.label(String.format(Locale.ROOT, "%4s", percentage + "%"), "status-percent");
        value.setMinWidth(Region.USE_PREF_SIZE);
        share.setMinWidth(Region.USE_PREF_SIZE);
        Label title = Ui.label(status.toString(), "status-label");
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        return Ui.row(4, dot, title, value, share);
    }

    private static VBox activity(Shell shell, ScrollPane scroll) {
        VBox items = new VBox();
        var rowHeight = Bindings.createDoubleBinding(
                () -> Math.clamp(36 + (scroll.getHeight() - 725) * .05, 36, 41), scroll.heightProperty());
        for (Activity event : shell.data().activity().stream().limit(4).toList()) {
            Glyph icon = switch (event.kind()) {
                case MEMBER -> Glyph.MEMBERS;
                case TRAINER -> Glyph.TRAINERS;
                case MEMBERSHIP -> Glyph.PLANS;
                case PAYMENT -> Glyph.PAYMENTS;
            };
            StackPane tile = new StackPane(icon.draw(19));
            tile.getStyleClass().addAll("event-icon", event.kind() == Activity.Kind.PAYMENT ? "event-accent" : "event-neutral");
            String description = event.detail().isBlank() ? event.title() : event.title() + " — " + event.detail();
            Label descriptionLine = Ui.label(description, "activity-description");
            descriptionLine.setMinWidth(0);
            descriptionLine.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(descriptionLine, Priority.ALWAYS);
            Label eventDate = Ui.label(stamp(shell, event.date()), "time-label");
            eventDate.setMinWidth(Region.USE_PREF_SIZE);
            HBox row = Ui.row(12, tile, descriptionLine, eventDate);
            Button open = Ui.button("", null, "feed-action", () -> shell.forms().openActivity(event));
            open.prefHeightProperty().bind(rowHeight);
            fitGraphic(open, row);
            open.setGraphic(row);
            open.setMaxWidth(Double.MAX_VALUE);
            open.setAccessibleText(description + ", " + eventDate.getText());
            open.setTooltip(new Tooltip(description));
            open.setId("activity-entry-" + items.getChildren().size());
            items.getChildren().add(open);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("Registrations, allocations and payments will appear here.", "empty-line"));
        }
        Button history = Ui.button("View all", Glyph.ARROW, "text-button", shell.forms()::activityHistory);
        history.setId("activity-history");
        HBox heading = Ui.row(12, Glyph.ACTIVITY.draw(20), Ui.label("Recent activity", "section-title"), Ui.space(), history);
        heading.getStyleClass().add("activity-heading");
        VBox panel = Ui.panel("activity-panel", 0, heading, items);
        panel.setId("dashboard-activity");
        return panel;
    }

    private static VBox expiring(Shell shell, GymOverview view) {
        Label title = Ui.label("Renewal queue", "section-title");
        List<Membership> memberships = view.expiring();
        VBox items = new VBox();
        for (Membership membership : memberships.stream().limit(RENEWAL_ROWS).toList()) {
            String name = view.memberName(membership);
            long days = ChronoUnit.DAYS.between(shell.today(), membership.end());
            String time = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
            Label person = Ui.label(name, "item-title");
            person.setTooltip(new Tooltip(name));
            var payment = view.payment(membership.id());
            Label plan = Ui.label(membership.planName(), "muted");
            plan.setMinWidth(0);
            Label due = Ui.label("· " + membership.end().format(Formats.SHORT_DATE), "muted");
            due.setMinWidth(Region.USE_PREF_SIZE);
            VBox words = new VBox(1, person, Ui.row(4, plan, due));
            words.setMinWidth(0);
            Label remaining = Ui.label(time, "renewal-days");
            if (days == 0) remaining.getStyleClass().add("renewal-today");
            remaining.setTooltip(new Tooltip("Expires " + Formats.date(membership.end())));

            Button renew = Ui.button("Renew", null, "mini-accent", () -> shell.forms().renew(membership));
            renew.setId("queue-renew-" + items.getChildren().size());
            renew.getStyleClass().add("queue-renew");
            Button details = Ui.button("", null, "renewal-name", () -> shell.forms().membershipDetails(membership, view));
            details.setGraphic(words);
            details.setAccessibleText("Subscription details for " + name + (payment == null ? ", unpaid" : ", paid"));
            details.setMinWidth(0);
            details.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(details, Priority.ALWAYS);
            fitGraphic(details, words);
            details.setTooltip(new Tooltip(name + " · " + membership.planName() + " · " + Formats.date(membership.end())));
            HBox row = Ui.row(6, details);
            if (payment == null) {
                Button pay = Ui.button("Pay", null, "mini-warning", () -> shell.forms().payment(membership));
                pay.setId("queue-pay-" + items.getChildren().size());
                pay.getStyleClass().add("queue-payment");
                pay.setTooltip(new Tooltip("No payment recorded. Record the subscription fee."));
                row.getChildren().add(pay);
            } else {
                Label paid = Ui.label("Paid", "queue-payment");
                paid.setId("queue-paid-" + items.getChildren().size());
                paid.getStyleClass().add("queue-paid");
                paid.setTooltip(new Tooltip("Payment recorded on " + Formats.date(payment.paidOn())));
                row.getChildren().add(paid);
            }
            row.getChildren().addAll(remaining, renew);
            String[] parts = name.strip().split("\\s+");
            String initials = parts[0].isEmpty() ? "•" : parts[0].substring(0, 1);
            if (parts.length > 1) initials += parts[parts.length - 1].substring(0, 1);
            Label avatar = Ui.label(initials, "queue-avatar");
            avatar.visibleProperty().bind(row.widthProperty().greaterThan(300));
            avatar.managedProperty().bind(avatar.visibleProperty());
            row.getChildren().add(0, avatar);
            row.getStyleClass().add("dashboard-list-row");
            row.setPrefHeight(43);
            row.setMaxHeight(65);
            VBox.setVgrow(row, Priority.ALWAYS);
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            HBox empty = Ui.row(8, Glyph.CHECK.draw(16), Ui.wrapped("No active subscriptions expire within seven days.", "muted"));
            empty.getStyleClass().add("renewal-outlook-row");
            VBox.setVgrow(empty, Priority.ALWAYS);
            items.getChildren().add(empty);
        }
        int outlookRows = RENEWAL_ROWS - items.getChildren().size();
        if (outlookRows > 0) {
            addRenewalOutlook(items, shell, view, outlookRows);
        }
        Button viewAll = Ui.button("View all (" + memberships.size() + ")", Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        long unpaid = shell.data().memberships().stream().filter(term -> view.payment(term.id()) == null).count();
        Button outstanding = Ui.button("Unpaid (" + unpaid + ")", null, "text-button",
                () -> shell.showMemberships("Unpaid"));
        outstanding.setId("view-unpaid");
        outstanding.setAccessibleText("View " + unpaid + " unpaid subscriptions");
        outstanding.setTooltip(new Tooltip("Counts all unpaid subscriptions in this workspace, including those outside the renewal queue."));
        HBox queueHeading = Ui.row(5, Glyph.PLANS.draw(18), title, Ui.space(), outstanding, viewAll);
        queueHeading.getStyleClass().add("renewal-heading");
        VBox.setVgrow(items, Priority.ALWAYS);
        int pending = memberships.size();
        Label pendingLabel = Ui.label(pending + (pending == 1 ? " renewal pending" : " renewals pending"), "renewal-pending");
        Label nextDue = Ui.label(pending == 0 ? "Next due: —"
                : "Next due: " + (memberships.getFirst().end().equals(shell.today()) ? "Today"
                : memberships.getFirst().end().format(Formats.SHORT_DATE)), "renewal-next");
        nextDue.setMinWidth(Region.USE_PREF_SIZE);
        HBox footer = Ui.row(7, Glyph.CLOCK.draw(16), pendingLabel, Ui.space(), nextDue);
        footer.getStyleClass().add("renewal-footer");
        return Ui.panel("renewal-panel", 4, queueHeading, items, footer);
    }

    private static void addRenewalOutlook(VBox items, Shell shell, GymOverview view, int rows) {
        LocalDate today = shell.today();
        LocalDate cutoff = today.plusDays(Membership.EXPIRY_WINDOW_DAYS);
        List<LocalDate> laterExpiries = shell.data().members().stream().map(member -> view.displayMembership(member.id()))
                .filter(Objects::nonNull).map(Membership::end).filter(end -> end.isAfter(cutoff)).toList();
        String next = laterExpiries.stream().min(Comparator.naturalOrder())
                .map(Formats.SHORT_DATE::format).orElse("None scheduled");
        LocalDate outlookEnd = today.plusDays(30);
        long expiringLater = laterExpiries.stream().filter(end -> !end.isAfter(outlookEnd)).count();
        long startingSoon = shell.data().memberships().stream().filter(term -> view.member(term.memberId()) != null
                && term.start().isAfter(today) && !term.start().isAfter(cutoff)).count();

        items.getChildren().add(Ui.label("Renewal outlook", "renewal-outlook-heading"));
        List<HBox> outlook = List.of(
                outlookRow("Next expiry after the queue", next),
                outlookRow("Expiring in 8–30 days", Long.toString(expiringLater)),
                outlookRow("Starting in the next 7 days", Long.toString(startingSoon)),
                outlookRow("Queue through", cutoff.format(Formats.SHORT_DATE)));
        items.getChildren().addAll(outlook.subList(0, rows));
    }

    private static HBox outlookRow(String title, String value) {
        Label amount = Ui.label(value, "item-title");
        amount.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = Ui.row(8, Ui.label(title, "muted"), Ui.space(), amount);
        row.getStyleClass().add("renewal-outlook-row");
        VBox.setVgrow(row, Priority.ALWAYS);
        return row;
    }

    private static void fitGraphic(Button button, Region graphic) {
        graphic.prefWidthProperty().bind(Bindings.createDoubleBinding(() -> {
            Insets insets = button.getInsets();
            return Math.max(0, button.getWidth() - insets.getLeft() - insets.getRight());
        }, button.widthProperty(), button.insetsProperty()));
    }

    private static String stamp(Shell shell, java.time.LocalDate date) {
        if (date.equals(shell.today())) return "Today";
        if (date.equals(shell.today().minusDays(1))) return "Yesterday";
        return date.format(Formats.SHORT_DATE);
    }
}
