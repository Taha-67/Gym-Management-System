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
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.paint.Color;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import static in.ironline.model.Membership.Status.*;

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
        HBox dateLine = Ui.row(8, Glyph.PLANS.draw(16), Ui.label(date, "overview-date"));
        VBox headerActions = new VBox(5, dateLine, actions);
        headerActions.setAlignment(Pos.CENTER_RIGHT);
        HBox header = RecordPages.header("Gym overview", "Your gym at a glance.", headerActions);
        header.setFillHeight(false);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setId("dashboard-heading");
        header.setMinHeight(Region.USE_PREF_SIZE);
        header.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(scroll.getHeight() - 576, 75, 103), scroll.heightProperty()));
        header.setMaxHeight(Region.USE_PREF_SIZE);
        GridPane primary = split(60, Revenue.panel(shell, view, scroll), expiring(shell, view));
        long assigned = shell.data().trainers().stream().filter(t -> !view.roster(t.id()).isEmpty()).count();
        Node members = summary("Members", shell.data().members().size(), view.count(ACTIVE) + " active  ·  "
                + view.count(EXPIRING) + " expiring  ·  " + view.count(UPCOMING) + " upcoming", Glyph.MEMBERS, () -> shell.showMembers("All statuses"));
        long trainersCount = shell.data().trainers().size();
        Node trainers = summary("Trainers", trainersCount, assigned + " with assignments  ·  "
                + (trainersCount - assigned) + " unassigned", Glyph.TRAINERS, () -> shell.navigate(Shell.Section.TRAINERS));
        GridPane metrics = new GridPane();
        metrics.setHgap(15);
        metrics.setId("dashboard-metrics");
        for (double share : new double[]{32.3, 31.7, 36}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(share);
            metrics.getColumnConstraints().add(column);
        }
        metrics.addRow(0, members, trainers, breakdown(shell, view));
        VBox content = new VBox(13, header, primary, metrics, activity(shell));
        content.getStyleClass().add("dashboard-page");
        final var compact = javafx.css.PseudoClass.getPseudoClass("compact");
        final var laptop = javafx.css.PseudoClass.getPseudoClass("laptop");
        content.pseudoClassStateChanged(compact, true);
        content.pseudoClassStateChanged(laptop, true);
        scroll.heightProperty().addListener((observable, previous, height) -> {
            content.pseudoClassStateChanged(compact, height.doubleValue() < 673);
            content.pseudoClassStateChanged(laptop, height.doubleValue() < 706);
        });
        scroll.setFitToHeight(false);
        scroll.setContent(content);
        scroll.setId("page-overview");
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
        VBox body = new VBox(5, Ui.row(9, icon.draw(18), Ui.label(title, "metric-label")),
                Ui.label(Long.toString(value), "metric-value"), Ui.label(note, "summary-note"));
        Pane illustration = icon.draw(74);
        illustration.getStyleClass().add("summary-illustration");
        StackPane graphic = new StackPane(illustration, body);
        StackPane.setAlignment(illustration, Pos.CENTER_RIGHT);
        StackPane.setAlignment(body, Pos.CENTER_LEFT);
        Button button = Ui.button("", null, "summary-button", action);
        fitGraphic(button, graphic);
        button.setGraphic(graphic);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        button.setAccessibleText(title + ", " + value + ", " + note);
        return button;
    }

    private static GridPane split(double primary, Node left, Node right) {
        GridPane row = new GridPane();
        row.setHgap(15);
        row.setId("dashboard-primary");
        for (double percent : new double[]{primary, 100 - primary}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(percent);
            row.getColumnConstraints().add(column);
        }
        row.addRow(0, left, right);
        row.setMaxHeight(Region.USE_PREF_SIZE);
        return row;
    }

    private static VBox breakdown(Shell shell, GymOverview view) {
        long members = shell.data().members().size();
        long active = view.count(ACTIVE) + view.count(EXPIRING);
        StackPane ring = new StackPane();
        ring.setMinSize(76, 76);
        ring.setPrefSize(76, 76);
        ring.setMaxSize(76, 76);
        Circle track = new Circle(38, 38, 34, Color.TRANSPARENT);
        track.getStyleClass().add("dial-track");
        track.setStroke(Color.web("#68716a"));
        track.setStrokeWidth(8);
        Pane dial = new Pane(track);
        long share = percent(active, members);
        Text number = new Text(share + "%");
        number.getStyleClass().add("dial-number");
        number.setBoundsType(TextBoundsType.VISUAL);
        ring.getChildren().addAll(dial, number);
        Button activeMembers = Ui.button("", null, "dial-button", () -> shell.showMembers("Active + expiring"));
        activeMembers.setGraphic(ring);
        activeMembers.setId("health-share");
        String shareDescription = share + "% of members are active or due to renew (" + active + " of " + members + ").";
        activeMembers.setTooltip(new Tooltip(shareDescription));
        activeMembers.setAccessibleText(shareDescription + " Open member directory.");

        VBox rows = new VBox(1);
        rows.getStyleClass().add("health-legend");
        rows.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(rows, Priority.ALWAYS);
        List<Membership.Status> statuses = List.of(ACTIVE, EXPIRING, EXPIRED, UPCOMING, NONE);
        List<String> colors = List.of("#b7e680", "#efcf65", "#d58e83", "#91b7cb", "#83918a");
        int countDigits = Math.max(2, Long.toString(members).length());
        double begin = 90;
        for (int i = 0; i < statuses.size(); i++) {
            Membership.Status status = statuses.get(i);
            long count = view.count(status);
            double sweep = members == 0 ? 0 : 360.0 * count / members;
            if (sweep > 0) dial.getChildren().add(segment(begin, sweep, colors.get(i)));
            begin -= sweep;
            Button row = Ui.button("", null, "health-link", () -> shell.showMembers(status.toString()));
            long percentage = percent(count, members);
            HBox entry = healthEntry(status.toString(), count, countDigits, percentage, colors.get(i));
            fitGraphic(row, entry);
            row.setGraphic(entry);
            row.setAccessibleText(status + ", " + count + " members, " + percentage + "%");
            row.setMaxWidth(Double.MAX_VALUE);
            rows.getChildren().add(row);
        }
        HBox health = Ui.row(15, activeMembers, rows);
        VBox.setVgrow(health, Priority.ALWAYS);
        return Ui.panel("breakdown-panel", 4,
                Ui.row(9, Glyph.HEALTH.draw(19), Ui.label("Membership health", "section-title")), health);
    }

    private static Arc segment(double start, double sweep, String color) {
        Arc arc = new Arc(38, 38, 34, 34, start, -sweep);
        arc.setType(ArcType.OPEN);
        arc.setFill(Color.TRANSPARENT);
        arc.setStroke(Color.web(color));
        arc.setStrokeWidth(8);
        return arc;
    }

    private static long percent(long count, long total) {
        return total == 0 ? 0 : Math.round(100.0 * count / total);
    }

    private static HBox healthEntry(String label, long count, int countDigits, long percentage, String color) {
        Circle dot = new Circle(4);
        dot.setFill(Color.web(color));
        String valueText = String.format(Locale.ROOT, "%02d", count);
        Label value = Ui.label(" ".repeat(countDigits - valueText.length()) + valueText, "health-count");
        Label share = Ui.label(String.format(Locale.ROOT, "%4s", percentage + "%"), "health-percent");
        value.setMinWidth(Region.USE_PREF_SIZE);
        share.setMinWidth(Region.USE_PREF_SIZE);
        Label title = Ui.label(label, "health-label");
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);
        return Ui.row(8, dot, title, value, share);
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
        for (Membership membership : memberships.stream().limit(4).toList()) {
            String name = view.memberName(membership);
            long days = ChronoUnit.DAYS.between(shell.today(), membership.end());
            String time = days == 0 ? "Today" : days == 1 ? "1 day" : days + " days";
            Label person = Ui.label(name, "item-title");
            person.setTooltip(new Tooltip(name));
            boolean unpaid = view.payment(membership.id()) == null;
            VBox words = new VBox(1, person,
                    Ui.label(membership.planName() + " · " + membership.end().format(Formats.SHORT_DATE), "muted"));
            words.setMinWidth(0);
            Label remaining = Ui.label(time, "renewal-days");
            if (days == 0) remaining.getStyleClass().add("renewal-today");
            remaining.setTooltip(new Tooltip("Expires " + Formats.date(membership.end())));

            Button renew = Ui.button("Renew", null, "mini-accent", () -> shell.forms().renew(membership));
            renew.setMinWidth(Region.USE_PREF_SIZE);
            Button details = Ui.button("", null, "renewal-name", () -> shell.forms().membershipDetails(membership, view));
            details.setGraphic(words);
            details.setAccessibleText("Subscription details for " + name + (unpaid ? ", unpaid" : ""));
            details.setMinWidth(0);
            details.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(details, Priority.ALWAYS);
            fitGraphic(details, words);
            details.setTooltip(new Tooltip(name + " · " + membership.planName() + " · " + Formats.date(membership.end())));
            HBox row = Ui.row(8, details);
            if (unpaid) {
                Button pay = Ui.button("Pay", null, "mini-warning", () -> shell.forms().payment(membership));
                pay.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(pay);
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
            VBox.setVgrow(row, Priority.ALWAYS);
            items.getChildren().add(row);
        }
        if (items.getChildren().isEmpty()) {
            items.getChildren().add(Ui.wrapped("No active subscriptions expire within seven days.", "empty-line"));
        }
        Button viewAll = Ui.button("View all (" + memberships.size() + ")", Glyph.ARROW, "text-button", shell::showExpiring);
        viewAll.setAccessibleText("View " + memberships.size() + " expiring memberships");
        viewAll.setId("view-expiring");
        long unpaid = shell.data().memberships().stream().filter(term -> view.payment(term.id()) == null).count();
        Button outstanding = Ui.button("Unpaid (" + unpaid + ")", null, "text-button",
                () -> shell.showMemberships("Unpaid"));
        outstanding.setId("view-unpaid");
        outstanding.setAccessibleText("View " + unpaid + " unpaid subscriptions");
        HBox queueHeading = Ui.row(5, Glyph.PLANS.draw(18), title, Ui.space(), outstanding, viewAll);
        queueHeading.getStyleClass().add("renewal-heading");
        VBox.setVgrow(items, Priority.ALWAYS);
        return Ui.panel("renewal-panel", 3, queueHeading, items);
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
