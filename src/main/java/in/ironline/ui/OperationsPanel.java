package in.ironline.ui;

import in.ironline.model.GymException;
import in.ironline.model.Member;
import in.ironline.model.Membership;
import in.ironline.model.Plan;
import in.ironline.model.Trainer;
import in.ironline.persistence.OperationsStore;
import in.ironline.persistence.OperationsStore.*;
import in.ironline.service.CsvCodec;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.GymService;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class OperationsPanel {
    private enum View {
        ATTENDANCE("Attendance"), HISTORY("Attendance history"), SCHEDULE("Trainer schedules"),
        RENEWALS("Renewals"), STAFF("Staff"), AUDIT("Audit history");

        private final String label;
        View(String label) { this.label = label; }
    }

    private final GymApp app;
    private final Shell shell;
    private final OperationsStore store;
    private final ScrollPane page = new ScrollPane();
    private boolean active;
    private final VBox body = new VBox(10);
    private final Label error = Ui.wrapped("", "danger");
    private Session session;
    private View view;
    private LocalDate from;
    private LocalDate through;

    OperationsPanel(GymApp app, Shell shell) {
        this.app = app;
        this.shell = shell;
        store = app.operations();
        VBox content = new VBox(11);
        content.getStyleClass().addAll("primary-page", "record-page");
        content.getChildren().addAll(
                new PageHero("Operations", "Attendance, schedules and staff access",
                        null, page, content).section(), body);
        body.getStyleClass().add("operations-content");
        page.setId("page-operations");
        page.getStyleClass().add("dashboard-scroll");
        page.setContent(content);
        page.setFitToWidth(true);
        page.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Ui.keepViewportLive(page);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
    }

    Node open() {
        if (active) return page;
        active = true;
        if (app.demo()) {
            run(() -> { store.initializeDemo(shell.today(), zone()); return null; }, ignored -> demoAccounts());
        } else {
            run(store::needsOwner, this::credentials);
        }
        return page;
    }

    void close() {
        active = false;
        store.signOut(session);
        session = null;
    }

    void ownerUnlocked() {
        if (session != null) refresh();
    }

    private void demoAccounts() {
        body.getChildren().setAll(Ui.wrapped("Choose a sample role to see its permitted operations.", "muted"), error);
        FlowPane roles = new FlowPane(8, 8);
        for (Role role : Role.values()) {
            roles.getChildren().add(Ui.button("Continue as " + role, null, "secondary",
                    () -> run(() -> store.demoSession(role), this::signedIn)));
        }
        body.getChildren().add(1, roles);
    }

    private void credentials(boolean setup) {
        TextField username = Ui.field("", "Username");
        TextField display = Ui.field("", "Display name");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Button submit = Ui.button(setup ? "Create owner account" : "Sign in", Glyph.CHECK, "primary", () -> {
            String login = username.getText();
            String name = display.getText();
            char[] secret = password.getText().toCharArray();
            password.clear();
            run(() -> {
                try {
                    return setup ? store.createOwner(login, name, secret) : store.signIn(login, secret);
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }, this::signedIn);
        });
        body.getChildren().setAll(Ui.wrapped(setup ? "Create the workspace’s first operations owner account."
                : "Sign in to access this workspace’s operations.", "muted"), field("Username", username));
        if (setup) body.getChildren().add(field("Display name", display));
        body.getChildren().addAll(field("Password", password), submit, error);
        body.getChildren().stream().filter(VBox.class::isInstance).map(VBox.class::cast).forEach(field -> field.setMaxWidth(360));
        password.setOnAction(event -> submit.fire());
    }

    private void signedIn(Session signedIn) {
        session = signedIn;
        app.setActiveSession(signedIn);
        if (!app.demo() && signedIn.staff().role() != Role.OWNER) app.restrictToOperations();
        select(signedIn.staff().role() == Role.TRAINER ? View.SCHEDULE : View.ATTENDANCE);
    }

    private void select(View selected) {
        view = selected;
        from = selected == View.SCHEDULE ? shell.today() : shell.today().minusDays(6);
        through = selected == View.SCHEDULE ? shell.today().plusDays(6) : shell.today();
        refresh();
    }

    private void refresh() {
        FlowPane tabs = new FlowPane(6, 6);
        List<View> visible = switch (session.staff().role()) {
            case OWNER -> List.of(View.values());
            case FRONT_DESK -> List.of(View.ATTENDANCE, View.HISTORY, View.SCHEDULE, View.RENEWALS);
            case TRAINER -> List.of(View.SCHEDULE);
        };
        for (View tab : visible) {
            tabs.getChildren().add(Ui.button(tab.label, null, tab == view ? "primary" : "secondary",
                    () -> select(tab)));
        }
        var account = Ui.row(8, Ui.label(session.staff().name() + " · " + session.staff().role(),
                "emphasis"), Ui.space(), Ui.button("Sign out", null, "secondary", () -> {
            store.signOut(session);
            session = null;
            app.setActiveSession(null);
            if (app.demo()) demoAccounts();
            else {
                app.lockLive();
            }
        }));
        if (!app.demo()) {
            account.getChildren().add(2, Ui.button("Change password", null, "secondary", this::showChangePassword));
        }
        if (app.liveLocked() && session.staff().role() == Role.OWNER) {
            account.getChildren().add(2, Ui.button("Unlock workspace", Glyph.CHECK, "primary", () -> app.unlockLive(session, error::setText)));
        }
        body.getChildren().setAll(account, tabs, error);
        switch (view) {
            case ATTENDANCE -> run(() -> store.visits(session, null, null, true), this::attendance);
            case HISTORY -> dateRange(() -> run(() -> store.visits(session, start(), end(), false), this::history));
            case SCHEDULE -> dateRange(() -> run(() -> store.schedule(session, start(), end()), this::schedule));
            case RENEWALS -> run(() -> { store.requireRenewalAccess(session); return null; }, ignored -> renewals());
            case STAFF -> run(() -> store.staff(session), this::staff);
            case AUDIT -> dateRange(() -> run(() -> store.activity(session, start(), end()), this::audit));
        }
    }

    private void dateRange(Runnable load) {
        DatePicker first = Ui.date(from);
        DatePicker last = Ui.date(through);
        body.getChildren().add(new FlowPane(8, 6, field("From", first), field("Through", last),
                Ui.button("Apply", Glyph.CHECK, "secondary", () -> {
                    try {
                        LocalDate a = Ui.readDate(first);
                        LocalDate b = Ui.readDate(last);
                        if (a == null || b == null || b.isBefore(a)) throw new GymException("Choose a valid date range.");
                        from = a;
                        through = b;
                        refresh();
                    } catch (GymException failure) {
                        error.setText(failure.getMessage());
                    }
                })));
        load.run();
    }

    private void attendance(List<Visit> visits) {
        ComboBox<Member> member = Ui.choice(shell.data().members().stream().sorted(Comparator.comparing(Member::name)).toList(),
                "Choose a member", Member::name);
        Button checkIn = Ui.button("Check in", Glyph.CHECK, "primary", () -> {
            Member selected = member.getValue();
            if (selected == null) { error.setText("Choose a member."); return; }
            mutate(() -> store.checkIn(session, selected.id()));
        });
        var table = visitTable(visits);
        table.mount(Ui.row(8, member, checkIn, Ui.space(), table.action("Check out", Glyph.CLOCK, "secondary",
                visit -> mutate(() -> store.checkOut(session, visit.id())))), null);
        append(table);
    }

    private void history(List<Visit> visits) {
        var table = visitTable(visits);
        table.mount(Ui.row(8, Ui.label(visits.stream().filter(v -> v.checkedOut() != null).count() + " completed", "muted"),
                Ui.space(), Ui.button("Export CSV", Glyph.EXPORT, "secondary", () -> {
                    String csv = CsvCodec.write(List.of("Member", "Check-in", "Check-out", "Status"), visits.stream()
                            .map(v -> List.of(v.member(), stamp(v.checkedIn()), stamp(v.checkedOut()),
                                    v.checkedOut() == null ? "Checked in" : "Completed")).toList(), true);
                    shell.saveBinary(app.stage(), "Export attendance",
                            "gymstack-attendance.csv", new FileChooser.ExtensionFilter("CSV files (*.csv)", "*.csv"),
                            () -> csv.getBytes(StandardCharsets.UTF_8));
                })), null);
        append(table);
    }

    private RecordsTable<Visit> visitTable(List<Visit> visits) {
        var table = new RecordsTable<Visit>(visits, "visits", "No visits", "Attendance appears here after check-in.");
        table.columns(Ui.textColumn("MEMBER", 220, Visit::member), Ui.textColumn("CHECK-IN", 155, v -> stamp(v.checkedIn())),
                Ui.textColumn("CHECK-OUT", 155, v -> stamp(v.checkedOut())),
                Ui.textColumn("STATUS", 120, v -> v.checkedOut() == null ? "Checked in" : "Completed"));
        return table;
    }

    private void schedule(List<Slot> slots) {
        var table = new RecordsTable<Slot>(slots, "entries", "No schedule entries", "Choose another date range or add availability.");
        table.columns(Ui.textColumn("TRAINER", 185, Slot::trainer), Ui.textColumn("START", 160, s -> stamp(s.starts())),
                Ui.textColumn("END", 160, s -> stamp(s.ends())), Ui.textColumn("AVAILABILITY", 130,
                s -> s.availability() == Availability.AVAILABLE ? "Available" : "Unavailable"));
        if (session.staff().role() == Role.TRAINER) {
            table.mount(Ui.label("Your schedule", "muted"), null);
        } else {
            ComboBox<Trainer> trainer = Ui.choice(shell.data().trainers(), "Choose a trainer", Trainer::name);
            ComboBox<Availability> availability = Ui.choice(List.of(Availability.values()), "Availability",
                    value -> value == Availability.AVAILABLE ? "Available" : "Unavailable");
            availability.setValue(Availability.AVAILABLE);
            DatePicker date = Ui.date(shell.today());
            TextField opens = Ui.field("09:00", "HH:mm");
            TextField closes = Ui.field("10:00", "HH:mm");
            FlowPane editor = new FlowPane(8, 5, field("Trainer", trainer), field("Date", date),
                    field("Start (24-hour)", opens), field("End (24-hour)", closes), field("Availability", availability));
            editor.getChildren().add(Ui.button("Add schedule", Glyph.PLUS, "primary", () -> {
                try {
                    Trainer selected = require(trainer, "Choose a trainer.");
                    LocalDate selectedDate = Ui.readDate(date);
                    Instant startAt = localTime(selectedDate, opens.getText());
                    Instant endAt = localTime(selectedDate, closes.getText());
                    Availability selectedAvailability = require(availability, "Choose availability.");
                    mutate(() -> store.schedule(session, selected.id(), startAt, endAt, selectedAvailability));
                } catch (GymException failure) { error.setText(failure.getMessage()); }
            }));
            table.mount(new VBox(7, editor, Ui.row(8, Ui.space(), table.action("Remove schedule", null, "secondary",
                    slot -> mutate(() -> store.removeSlot(session, slot.id()))))), null);
        }
        append(table);
    }

    private void renewals() {
        GymOverview overview = new GymOverview(shell.data(), shell.today());
        List<Membership> due = shell.data().members().stream().flatMap(member -> overview.terms(member.id()).stream().limit(1))
                .filter(term -> !term.start().isAfter(shell.today()) && !term.end().isAfter(shell.today().plusDays(30)))
                .sorted(Comparator.comparing(Membership::end)).toList();
        ComboBox<Plan> plan = Ui.choice(shell.data().plans().stream().filter(Plan::offered).toList(),
                "Choose renewal plan", p -> p.name() + " · " + Formats.money(p.fee(), p.currencyCode()));
        var table = new RecordsTable<Membership>(due, "renewals", "No renewals in the next 30 days",
                "Expired latest terms are also included when eligible.");
        table.columns(Ui.textColumn("MEMBER", 185, overview::memberName), Ui.textColumn("PLAN", 140, Membership::planName),
                Ui.textColumn("EXPIRY", 125, term -> Formats.date(term.end())),
                Ui.textColumn("STATUS", 105, term -> overview.status(term).toString()));
        table.mount(Ui.row(8, plan, Ui.space(), table.action("Renew", Glyph.RENEW, "primary", term -> {
            Plan chosen = plan.getValue();
            if (chosen == null) { error.setText("Choose a renewal plan."); return; }
            mutate(() -> {
                String actor = store.renewalActor(session);
                app.service().renewMembership(term.id(), chosen.id(), actor);
            });
        })), Ui.label("Due within 30 days, including expired latest terms", "muted"));
        append(table);
    }

    private void staff(List<Staff> staff) {
        TextField username = Ui.field("", "Username");
        TextField name = Ui.field("", "Display name");
        PasswordField password = new PasswordField();
        ComboBox<Role> role = Ui.choice(List.of(Role.FRONT_DESK, Role.TRAINER), "Role", Role::toString);
        role.setValue(Role.FRONT_DESK);
        ComboBox<Trainer> trainer = Ui.choice(shell.data().trainers(), "Linked trainer", Trainer::name);
        trainer.disableProperty().bind(role.valueProperty().isNotEqualTo(Role.TRAINER));
        var table = new RecordsTable<Staff>(staff, "accounts", "No staff", "Add a front-desk or trainer account.");
        table.columns(Ui.textColumn("NAME", 180, Staff::name), Ui.textColumn("USERNAME", 130, Staff::username),
                Ui.textColumn("ROLE", 125, account -> account.role().toString()),
                Ui.textColumn("STATUS", 100, account -> account.enabled() ? "Enabled" : "Disabled"));
        FlowPane form = new FlowPane(8, 5, field("Username", username), field("Display name", name),
                field("Password", password), field("Role", role), field("Linked trainer", trainer));
        form.getChildren().add(Ui.button("Add staff account", Glyph.PLUS, "primary", () -> {
            String login = username.getText();
            String display = name.getText();
            Role selected = role.getValue();
            Trainer linked = selected == Role.TRAINER ? trainer.getValue() : null;
            char[] secret = password.getText().toCharArray();
            password.clear();
            mutate(() -> {
                try {
                    store.addStaff(session, login, display, selected, linked == null ? null : linked.id(), secret);
                } finally {
                    Arrays.fill(secret, '\0');
                }
            });
        }));
        table.mount(new VBox(7, form, Ui.row(8, Ui.space(), table.action("Enable / disable", null, "secondary",
                account -> mutate(() -> store.setStaffEnabled(session, account.id(), !account.enabled()))))), null);
        append(table);
    }

    private void audit(List<Audit> audit) {
        var table = new RecordsTable<Audit>(audit, "events", "No operational activity", "Choose a different date range.");
        table.columns(Ui.textColumn("WHEN", 150, entry -> stamp(entry.at())), Ui.textColumn("STAFF", 175, Audit::actor),
                Ui.textColumn("ACTION", 185, Audit::action), Ui.textColumn("SUBJECT", 140, Audit::subject));
        table.mount(Ui.label("Attendance, schedule and staff account changes", "muted"), null);
        append(table);
        shell.data().activity().stream().filter(event -> event.title().equals("Membership renewed"))
                .filter(event -> !event.date().isBefore(from) && !event.date().isAfter(through)).forEach(event ->
                        body.getChildren().add(Ui.wrapped(Formats.date(event.date()) + " · " + event.title() + " — " +
                                event.detail(), "muted")));
    }

    private void showChangePassword() {
        if (session == null || app.demo()) return;
        PasswordField current = new PasswordField();
        PasswordField updated = new PasswordField();
        Label dialogError = Ui.wrapped("", "form-error");
        VBox box = new VBox(10,
                Ui.label("Change password", "dialog-title"),
                Ui.wrapped("Signed in as " + session.staff().name() + " (" + session.staff().username() + ").", "muted"),
                field("Current password", current),
                field("New password (12–256 characters)", updated),
                dialogError);
        box.setPadding(new javafx.geometry.Insets(18));
        box.getStyleClass().add("app-shell");
        javafx.stage.Stage modal = new javafx.stage.Stage();
        modal.initOwner(app.stage());
        modal.initModality(javafx.stage.Modality.WINDOW_MODAL);
        modal.setTitle("Change password");
        box.getChildren().add(Ui.row(8, Ui.space(),
                Ui.button("Cancel", null, "secondary", modal::close),
                Ui.button("Update password", Glyph.CHECK, "primary", () -> {
                    char[] cur = current.getText().toCharArray();
                    char[] nxt = updated.getText().toCharArray();
                    current.clear();
                    updated.clear();
                    app.run(() -> {
                        try {
                            store.changePassword(session, cur, nxt);
                            return null;
                        } finally {
                            Arrays.fill(cur, '\0');
                            Arrays.fill(nxt, '\0');
                        }
                    }, ignored -> {
                        modal.close();
                        shell.notice("Password updated.", false);
                        refresh();
                    }, dialogError::setText);
                })));
        javafx.scene.Scene modalScene = new javafx.scene.Scene(box, 420, 310);
        modalScene.getStylesheets().setAll(app.stage().getScene().getStylesheets());
        modal.setScene(modalScene);
        modal.show();
    }

    private void append(RecordsTable<?> table) {
        body.getChildren().add(table);
    }

    private <T> void run(Callable<T> action, Consumer<T> loaded) {
        error.setText("");
        body.setDisable(true);
        app.run(action, value -> {
            body.setDisable(false);
            if (active) {
                shell.notice("Ready", false);
                loaded.accept(value);
            } else if (value instanceof Session discarded) store.signOut(discarded);
        }, message -> {
            body.setDisable(false);
            if (session != null && !app.demo() && !store.isSessionValid(session)) {
                session = null;
                app.lockLive();
                return;
            }
            error.setText(message);
        });
    }

    @FunctionalInterface private interface Mutation { void run() throws Exception; }

    private void mutate(Mutation action) {
        run(() -> { action.run(); return null; }, ignored -> { shell.refresh(); refresh(); });
    }

    private ZoneId zone() { return app.settings().zoneId(); }
    private Instant start() { return from.atStartOfDay(zone()).toInstant(); }
    private Instant end() { return through.plusDays(1).atStartOfDay(zone()).toInstant(); }

    private String stamp(Instant time) {
        if (time == null) return "—";
        var localized = time.atZone(zone());
        return Formats.date(localized.toLocalDate()) + " · " + localized.toLocalTime().format(
                java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
    }

    private Instant localTime(LocalDate date, String text) throws GymException {
        try {
            if (date == null) throw new GymException("Choose a date.");
            LocalDateTime local = date.atTime(LocalTime.parse(text.strip()));
            var offsets = zone().getRules().getValidOffsets(local);
            if (offsets.size() != 1) throw new GymException("Choose a time outside the clock-change interval.");
            return local.toInstant(offsets.getFirst());
        } catch (DateTimeParseException failure) {
            throw new GymException("Enter a time in 24-hour HH:mm format.");
        }
    }

    private static VBox field(String name, Control input) {
        Label label = Ui.label(name, "muted");
        label.setLabelFor(input);
        return new VBox(4, label, input);
    }

    private static <T> T require(ComboBox<T> input, String message) throws GymException {
        if (input.getValue() == null) throw new GymException(message);
        return input.getValue();
    }
}
