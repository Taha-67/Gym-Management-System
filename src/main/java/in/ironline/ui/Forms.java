package in.ironline.ui;

import in.ironline.model.*;
import in.ironline.persistence.BackupEntry;
import in.ironline.persistence.FileGymStore;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.GymService;
import in.ironline.service.Money;
import in.ironline.service.RevenueReport;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Screen;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

import static in.ironline.service.Formats.date;
import static in.ironline.service.Formats.money;

final class Forms {
    private static final int DIALOG_WIDTH = 512;
    private final GymApp app;
    private final Shell shell;

    Forms(GymApp app, Shell shell) {
        this.app = app;
        this.shell = shell;
    }

    void workspaceSettings() {
        WorkspaceSettings settings = app.settings();
        TextField name = text("settings-gym-name", settings.gymName(), "Gym name");
        TextField branch = text("settings-branch", settings.branch(), "Branch name");
        TextField location = text("settings-location", settings.location(), "Address or location");
        TextField opens = text("settings-opens", settings.opens() == null ? "" : settings.opens().toString(), "e.g. 06:00");
        TextField closes = text("settings-closes", settings.closes() == null ? "" : settings.closes().toString(), "e.g. 22:00");
        var openDays = new EnumMap<DayOfWeek, CheckBox>(DayOfWeek.class);
        FlowPane weekdays = new FlowPane(10, 3);
        for (DayOfWeek day : DayOfWeek.values()) {
            CheckBox enabled = new CheckBox(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            enabled.setAccessibleText(day.getDisplayName(TextStyle.FULL, Locale.ENGLISH));
            enabled.setSelected(settings.openDays().contains(day));
            openDays.put(day, enabled);
            weekdays.getChildren().add(enabled);
        }
        String chooseMethod = "Ask when recording";
        List<String> methods = new ArrayList<>(List.of(chooseMethod));
        Arrays.stream(Payment.Method.values()).map(Payment.Method::toString).forEach(methods::add);
        ComboBox<String> method = Ui.choice(methods, "Default payment method", value -> value);
        method.setId("settings-payment-method");
        method.setValue(settings.paymentMethod() == null ? chooseMethod : settings.paymentMethod().toString());
        CheckBox renewals = new CheckBox("Show the renewal count on the notification bell");
        renewals.setId("settings-renewal-badge");
        renewals.setSelected(settings.renewalBadge());

        record LocaleChoice(String tag, String label) { @Override public String toString() { return label; } }
        List<LocaleChoice> locales = new ArrayList<>(List.of(
                new LocaleChoice("en-IN", "English (India)"),
                new LocaleChoice("en-US", "English (United States)"),
                new LocaleChoice("en-GB", "English (United Kingdom)"),
                new LocaleChoice("en-AU", "English (Australia)"),
                new LocaleChoice("en-CA", "English (Canada)"),
                new LocaleChoice("en-SG", "English (Singapore)"),
                new LocaleChoice("hi-IN", "Hindi (India)"),
                new LocaleChoice("de-DE", "German (Germany)"),
                new LocaleChoice("fr-FR", "French (France)"),
                new LocaleChoice("es-ES", "Spanish (Spain)"),
                new LocaleChoice("ja-JP", "Japanese (Japan)"),
                new LocaleChoice("ar-AE", "Arabic (UAE)")
        ));
        if (locales.stream().noneMatch(c -> c.tag().equalsIgnoreCase(settings.localeTag()))) {
            locales.addFirst(new LocaleChoice(settings.localeTag(), settings.localeTag()));
        }
        ComboBox<LocaleChoice> localeBox = Ui.choice(locales, "Locale", LocaleChoice::label);
        localeBox.setId("settings-locale");
        localeBox.setValue(locales.stream().filter(c -> c.tag().equalsIgnoreCase(settings.localeTag())).findFirst().orElse(locales.getFirst()));

        List<Money.CurrencyOption> currencies = new ArrayList<>(Money.PRESETS);
        if (currencies.stream().noneMatch(c -> c.code().equalsIgnoreCase(settings.currencyCode()))) {
            currencies.addFirst(new Money.CurrencyOption(settings.currencyCode(), settings.currencyCode()));
        }
        ComboBox<Money.CurrencyOption> currencyBox = Ui.choice(currencies, "Currency", Money.CurrencyOption::label);
        currencyBox.setId("settings-currency");
        currencyBox.setValue(currencies.stream().filter(c -> c.code().equalsIgnoreCase(settings.currencyCode())).findFirst().orElse(currencies.getFirst()));

        List<String> zones = new ArrayList<>(List.of(
                "Asia/Kolkata", "UTC", "America/New_York", "America/Chicago", "America/Los_Angeles",
                "America/Toronto", "Europe/London", "Europe/Berlin", "Europe/Paris",
                "Asia/Dubai", "Asia/Singapore", "Asia/Tokyo", "Australia/Sydney"
        ));
        if (!zones.contains(settings.timeZoneId())) zones.addFirst(settings.timeZoneId());
        ComboBox<String> zoneBox = Ui.choice(zones, "Time zone", z -> z);
        zoneBox.setId("settings-timezone");
        zoneBox.setValue(settings.timeZoneId());

        ComboBox<WorkspaceSettings.DateStyle> dateStyleBox = Ui.choice(
                List.of(WorkspaceSettings.DateStyle.values()), "Date format", WorkspaceSettings.DateStyle::toString);
        dateStyleBox.setId("settings-date-format");
        dateStyleBox.setValue(settings.dateFormat());

        TextField gymPhone = text("settings-gym-phone", settings.gymPhone(), "Desk or support phone");
        TextField gymEmail = text("settings-gym-email", settings.gymEmail(), "billing@example.com");
        TextField taxId = text("settings-tax-id", settings.taxId(), "Optional GST / VAT / Tax ID");
        TextField receiptPrefix = text("settings-receipt-prefix", settings.receiptPrefix(), "e.g. GS or INV");
        TextField receiptFooter = text("settings-receipt-footer", settings.receiptFooter(), "Shown at the bottom of receipts");
        WorkspaceSettings.GymLogo[] logoRef = {settings.logo()};
        Label logoStatus = Ui.label(logoRef[0].isEmpty() ? "Using GymStack mark (no custom logo)"
                : "Custom logo (" + formatBytes(logoRef[0].bytes().length) + ")", "muted");
        logoStatus.setId("settings-logo-status");
        Button uploadLogo = Ui.button("Upload logo…", Glyph.PLUS, "secondary", () -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose gym logo (PNG or JPEG, max 512 KB)");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg"));
            File chosen = chooser.showOpenDialog(app.stage());
            if (chosen == null) return;
            try {
                byte[] bytes = Files.readAllBytes(chosen.toPath());
                if (javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes)) == null) {
                    shell.notice("Choose a valid PNG or JPEG image.", true);
                    return;
                }
                logoRef[0] = WorkspaceSettings.GymLogo.of(bytes);
                logoStatus.setText(chosen.getName() + " (" + formatBytes(bytes.length) + ")");
            } catch (IOException | IllegalArgumentException failure) {
                shell.notice(failure.getMessage() == null ? "Could not read logo image." : failure.getMessage(), true);
            }
        });
        uploadLogo.setId("settings-logo-upload");
        Button clearLogo = Ui.button("Clear", Glyph.CLOSE, "quiet-danger", () -> {
            logoRef[0] = WorkspaceSettings.GymLogo.EMPTY;
            logoStatus.setText("Using GymStack mark (no custom logo)");
        });
        clearLogo.setId("settings-logo-clear");

        VBox profile = settingsSection("Gym profile", Ui.row(12, field("Gym name", name), field("Branch", branch)),
                field("Location", location));
        VBox hours = settingsSection("Business hours", weekdays,
                Ui.row(12, field("Opens (24-hour)", opens), field("Closes (24-hour)", closes)));
        VBox regional = settingsSection("Region, currency and timezone",
                Ui.row(12, field("Locale", localeBox), field("Workspace currency", currencyBox)),
                Ui.row(12, field("Time zone", zoneBox), field("Date format", dateStyleBox)));
        VBox receiptBranding = settingsSection("Receipts and branding",
                Ui.row(12, field("Gym phone", gymPhone), field("Gym email", gymEmail)),
                Ui.row(12, field("Tax / GST ID", taxId), field("Receipt prefix", receiptPrefix)),
                field("Receipt footer", receiptFooter),
                Ui.row(8, logoStatus, Ui.space(), uploadLogo, clearLogo));
        VBox operations = settingsSection("Billing and notifications", field("Default payment method", method), renewals);
        String storageSummary = app.store().databaseFile().getFileName() + " · SQLite v" + FileGymStore.SCHEMA_VERSION
                + (app.store().hasLegacyArchive() ? " (legacy .ser preserved)" : "");
        Button openBackups = Ui.button("Backups & restore…", Glyph.DISK, "secondary", () -> {
            // Close settings after dialog reference is resolved below via lookup or runLater on active window.
        });
        openBackups.setId("settings-backups-button");
        HBox backupSummaryRow = Ui.row(12, Ui.label(storageSummary, "muted"), Ui.space(), openBackups);
        VBox reliability = settingsSection("Data safety and backups", backupSummaryRow);
        String workspace = app.demo() ? "Demo" : "Live";
        openBackups.setOnAction(event -> {
            if (openBackups.getScene() != null && openBackups.getScene().getWindow() != null) {
                openBackups.getScene().getWindow().hide();
            }
            Platform.runLater(this::backups);
        });
        form("Settings", workspace + " workspace preferences are stored on this device.", "Save settings", name, () -> {
            LocalTime opening;
            LocalTime closing;
            try {
                opening = opens.getText().isBlank() ? null : LocalTime.parse(opens.getText().strip());
                closing = closes.getText().isBlank() ? null : LocalTime.parse(closes.getText().strip());
            } catch (DateTimeParseException invalid) {
                throw new GymException("Enter both times in 24-hour format, such as 06:00 and 22:00, or leave both blank.");
            }
            String emailVal = gymEmail.getText().strip();
            if (!emailVal.isEmpty() && !emailVal.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
                throw new GymException("Enter a valid gym email address or leave it blank.");
            }
            var days = EnumSet.noneOf(DayOfWeek.class);
            openDays.forEach((day, check) -> { if (check.isSelected()) days.add(day); });
            Payment.Method defaultMethod = Arrays.stream(Payment.Method.values())
                    .filter(option -> option.toString().equals(method.getValue())).findFirst().orElse(null);
            WorkspaceSettings updated;
            try {
                updated = new WorkspaceSettings(name.getText().strip(), branch.getText().strip(), location.getText().strip(),
                        opening, closing, days, defaultMethod, renewals.isSelected(),
                        localeBox.getValue().tag(), currencyBox.getValue().code(),
                        zoneBox.getValue(), dateStyleBox.getValue(),
                        gymPhone.getText().strip(), emailVal, taxId.getText().strip(),
                        receiptPrefix.getText().strip(), receiptFooter.getText().strip(), logoRef[0]);
            } catch (IllegalArgumentException invalid) {
                throw new GymException(invalid.getMessage());
            }
            return () -> app.saveSettings(updated);
        }, "Workspace settings saved.", profile, hours, regional, receiptBranding, operations, reliability);
    }

    private static VBox settingsSection(String title, Node... fields) {
        VBox section = new VBox(8, fields);
        section.getChildren().addFirst(Ui.label(title, "section-title"));
        section.getStyleClass().add("settings-section");
        return section;
    }

    void dailySchedule() {
        LocalDate today = shell.today();
        DatePicker picker = Ui.date(today);
        picker.setId("schedule-date");
        picker.setAccessibleText("Schedule date");
        picker.setEditable(false);
        Button previous = Ui.button("‹", null, "secondary", () -> picker.setValue(picker.getValue().minusDays(1)));
        previous.setAccessibleText("Previous day");
        Button next = Ui.button("›", null, "secondary", () -> picker.setValue(picker.getValue().plusDays(1)));
        next.setId("schedule-next-day");
        next.setAccessibleText("Next day");
        Button current = Ui.button("Today", null, "secondary", () -> picker.setValue(today));
        HBox.setHgrow(picker, Priority.ALWAYS);
        VBox results = new VBox(4);
        results.setId("schedule-results");
        WorkspaceSettings settings = app.settings();
        String venue = List.of(settings.gymName(), settings.branch(), settings.location()).stream()
                .filter(text -> !text.isBlank()).collect(Collectors.joining(" · "));
        VBox content = new VBox(12, Ui.row(8, previous, picker, next, current), results);
        Dialog<ButtonType> dialog = createDetailDialog("Daily schedule",
                venue.isEmpty() ? "Subscriptions and payments by day." : venue, content);
        GymData data = shell.data();
        GymOverview view = overview();
        showScheduleDay(dialog, results, data, view, settings, today);
        picker.valueProperty().addListener((observable, before, selected) -> {
            if (selected == null) return;
            showScheduleDay(dialog, results, data, view, settings, selected);
            dialog.getDialogPane().getScene().getWindow().sizeToScene();
        });
        dialog.show();
    }

    private void showScheduleDay(Dialog<ButtonType> dialog, VBox results, GymData data, GymOverview view,
                                 WorkspaceSettings settings, LocalDate day) {
        var starts = data.memberships().stream().filter(term -> term.start().equals(day)).toList();
        var ends = data.memberships().stream().filter(term -> term.end().equals(day)).toList();
        var payments = data.payments().stream().filter(payment -> payment.paidOn().equals(day)).toList();
        results.getChildren().setAll(fact("Business hours", settings.hours(day.getDayOfWeek())),
                fact("Subscriptions starting", Integer.toString(starts.size())),
                fact("Subscriptions ending", Integer.toString(ends.size())),
                fact("Payments recorded", payments.size() + "  ·  "
                        + Formats.moneyTotals(GymOverview.totalByCurrency(payments), settings)));
        for (Membership term : starts) results.getChildren().add(scheduleSubscription(dialog, term, view, "Starts"));
        for (Membership term : ends) results.getChildren().add(scheduleSubscription(dialog, term, view, "Ends"));
        for (Payment payment : payments) {
            results.getChildren().add(detailAction(dialog,
                    payment.memberName() + " · " + money(payment.amount(), payment.currencyCode()),
                    Glyph.PAYMENTS, "text-button", () -> paymentDetails(payment)));
        }
        if (starts.isEmpty() && ends.isEmpty() && payments.isEmpty()) {
            results.getChildren().add(Ui.wrapped("No subscription dates or payments on this day.", "empty-line"));
        }
    }

    private Button scheduleSubscription(Dialog<ButtonType> dialog, Membership term, GymOverview view, String verb) {
        return detailAction(dialog, verb + " · " + view.memberName(term) + " · " + term.planName(),
                Glyph.PLANS, "text-button", () -> membershipDetails(term, view));
    }

    void member(Member current) {
        TextField name = text("member-name", current == null ? "" : current.name(), "Full name");
        TextField phone = text("member-phone", current == null ? "" : current.phone(), "10-digit number");
        TextField email = text("member-email", current == null ? "" : current.email(), "name@example.com");
        form(current == null ? "Register member" : "Edit member",
                "Name and phone are required. Email is optional.", current == null ? "Register" : "Save changes",
                name, () -> {
                    String newName = name.getText(), newPhone = phone.getText(), newEmail = email.getText();
                    UUID id = current == null ? null : current.id();
                    return () -> service().saveMember(id, newName, newPhone, newEmail);
                }, current == null ? "Member registered." : "Member updated.",
                field("Full name", name), field("Phone", phone), field("Email", email));
    }

    void memberDetails(Member member, GymOverview overview) {
        Membership membership = overview.displayMembership(member.id());
        Membership.Status status = overview.status(member);
        Payment payment = membership == null ? null : overview.payment(membership.id());

        VBox facts = new VBox(0,
                fact("Member ID", member.shortCode()),
                fact("Phone", member.phone()),
                fact("Email", member.email().isBlank() ? "—" : member.email()),
                fact("Joined", date(member.joinedOn())),
                fact("Trainer", overview.trainerName(member)),
                factChip("Membership status", status.toString(), RecordPages.statusColor(status)));
        if (membership != null) {
            facts.getChildren().addAll(
                    fact("Membership", membership.planName() + " · " + membership.term()),
                    fact("Current term", date(membership.start()) + " to " + date(membership.end())),
                    factChip("Fee payment", payment == null ? "Unpaid" : "Paid · " + payment.receiptNumber(),
                            payment == null ? "chip-expiring" : "chip-active"));
        }
        List<Membership> terms = overview.terms(member.id());
        if (terms.size() > 1) {
            facts.getChildren().add(list("Subscription history", terms.stream()
                    .map(term -> term.planName() + "  ·  " + date(term.start()) + " to " + date(term.end())).toList()));
        }

        Dialog<ButtonType> dlg = createDetailDialog(member.name(), "Member profile · " + member.shortCode(), facts);
        FlowPane quick = detailActions();
        quick.getChildren().addAll(
                detailAction(dlg, "Edit profile", Glyph.EDIT, "", () -> member(member)),
                detailAction(dlg, "Allocate trainer", Glyph.ALLOCATION, "", () -> allocateMember(member))
        );
        if (membership == null) {
            quick.getChildren().add(detailAction(dlg, "Start subscription", Glyph.PLUS, "primary", () -> membership(member)));
        } else {
            Membership latest = terms.getFirst();
            quick.getChildren().add(detailAction(dlg, "Renew", Glyph.RENEW, "", () -> renew(latest)));
            if (payment == null) {
                quick.getChildren().add(detailAction(dlg, "Record payment", Glyph.PAYMENTS, "primary", () -> payment(membership)));
            }
        }
        facts.getChildren().add(quick);
        dlg.show();
    }

    void removeMember(Member member) {
        confirm("Remove " + member.name() + "?",
                "This removes the member from the directory and releases their trainer allocation. Past subscription and payment records stay in history.",
                "Remove member", () -> service().removeMember(member.id()), "Member removed.");
    }

    void trainer(Trainer current) {
        TextField name = text("trainer-name", current == null ? "" : current.name(), "Full name");
        TextField phone = text("trainer-phone", current == null ? "" : current.phone(), "10-digit number");
        TextField specialty = text("trainer-specialty", current == null ? "" : current.specialty(), "e.g. Strength & conditioning");
        TextField capacity = text("trainer-capacity", current == null ? "5" : Integer.toString(current.capacity()), "1 to 100");
        form(current == null ? "Add trainer" : "Edit trainer",
                "Capacity sets the maximum number of members who can be assigned.",
                current == null ? "Add trainer" : "Save changes", name, () -> {
                    String newName = name.getText(), newPhone = phone.getText(), newSpecialty = specialty.getText();
                    int newCapacity;
                    try {
                        newCapacity = Integer.parseInt(capacity.getText().strip());
                    } catch (NumberFormatException invalid) {
                        throw new GymException("Enter a whole number for trainer capacity.");
                    }
                    UUID id = current == null ? null : current.id();
                    return () -> service().saveTrainer(id, newName, newPhone, newSpecialty, newCapacity);
                }, current == null ? "Trainer added." : "Trainer updated.",
                field("Full name", name), field("Phone", phone),
                Ui.row(12, field("Specialty", specialty), field("Member capacity", capacity)));
    }

    void trainerDetails(Trainer trainer, GymOverview overview) {
        List<Member> members = overview.roster(trainer.id());
        int open = trainer.capacity() - members.size();
        HBox loadBar = DashboardCharts.segmentedBar(members.size(), Math.max(1, trainer.capacity()), 5);
        loadBar.setPrefWidth(110);
        loadBar.setMaxWidth(110);
        Label loadLbl = Ui.label(open + " open · " + members.size() + " of " + trainer.capacity() + " assigned", "emphasis");
        HBox loadValue = Ui.row(10, loadBar, loadLbl);
        loadValue.setAlignment(Pos.CENTER_LEFT);
        Label key = Ui.label("Availability", "muted");
        key.setMinWidth(128);
        HBox availabilityRow = Ui.row(12, key, loadValue);
        availabilityRow.getStyleClass().add("detail-line");

        VBox facts = new VBox(0,
                fact("Trainer ID", trainer.shortCode()),
                fact("Specialty", trainer.specialty()),
                fact("Phone", trainer.phone()),
                availabilityRow,
                list("Assigned members", members.stream().map(member -> member.name() + "  ·  " + member.shortCode()).toList()));

        Dialog<ButtonType> dlg = createDetailDialog(trainer.name(), "Trainer roster · " + trainer.shortCode(), facts);
        Button allocBtn = detailAction(dlg, "Allocate member", Glyph.ALLOCATION, open > 0 ? "primary" : "", () -> allocateTrainer(trainer));
        allocBtn.setDisable(open <= 0);
        FlowPane quick = detailActions(
                detailAction(dlg, "Edit trainer", Glyph.EDIT, "", () -> trainer(trainer)), allocBtn);
        facts.getChildren().add(quick);
        dlg.show();
    }

    void removeTrainer(Trainer trainer, GymOverview view) {
        int count = view.roster(trainer.id()).size();
        confirm("Remove " + trainer.name() + "?",
                count == 0 ? "This trainer will be removed from the directory."
                        : "This removes the trainer and clears " + count + (count == 1 ? " member’s allocation." : " members’ allocations."),
                "Remove trainer", () -> service().removeTrainer(trainer.id()), "Trainer removed.");
    }

    void allocateMember(Member member) {
        GymOverview view = overview();
        List<TrainerOption> options = new ArrayList<>();
        options.add(new TrainerOption(null, "Unassigned"));
        for (Trainer trainer : sortedTrainers()) {
            int places = trainer.capacity() - view.roster(trainer.id()).size();
            String availability = places == 0 ? "At capacity" : places + (places == 1 ? " place open" : " places open");
            if (places > 0 || trainer.id().equals(member.trainerId())) {
                options.add(new TrainerOption(trainer.id(), trainer.name() + "  ·  " + availability));
            }
        }
        ComboBox<TrainerOption> choice = Ui.choice(options, "Choose a trainer", TrainerOption::title);
        choice.setId("allocation-trainer");
        choice.setValue(options.stream().filter(option -> java.util.Objects.equals(option.id(), member.trainerId()))
                .findFirst().orElse(options.getFirst()));
        form("Allocate trainer", "Member: " + member.name(), "Save allocation", choice, () -> {
            TrainerOption selection = selected(choice, "Choose a trainer or select Unassigned.");
            return () -> service().allocateTrainer(member.id(), selection.id());
        }, "Trainer allocation saved.", field("Trainer", choice));
    }

    void allocateTrainer(Trainer trainer) {
        List<Member> choices = sortedMembers().stream()
                .filter(member -> !trainer.id().equals(member.trainerId())).toList();
        long places = trainer.capacity() - overview().roster(trainer.id()).size();
        if (places == 0 || choices.isEmpty()) {
            detail("Allocate trainer", trainer.name(),
                    Ui.wrapped(places == 0 ? "This trainer is at capacity. Review their roster or free a place from Members."
                            : "There are no other members available to allocate.", "muted"));
            return;
        }
        GymOverview view = overview();
        ComboBox<Member> choice = Ui.choice(choices, "Choose a member", member -> member.name() + "  ·  " + view.trainerName(member));
        choice.setId("allocation-member");
        form("Allocate member", "Trainer: " + trainer.name() + " · " + places
                + (places == 1 ? " place open" : " places open"), "Save allocation", choice, () -> {
            Member member = selected(choice, "Choose a member.");
            return () -> service().allocateTrainer(member.id(), trainer.id());
        }, "Trainer allocation saved.", field("Member", choice),
                Ui.wrapped("Choosing a member with a trainer transfers their allocation.", "muted"));
    }

    void plan(Plan current) {
        String activeCurrency = current == null ? app.settings().currencyCode() : current.currencyCode();
        String currencySym = Money.symbol(activeCurrency, app.settings().locale()).trim();
        TextField name = text("plan-name", current == null ? "" : current.name(), "Plan name");
        ComboBox<Plan.Term> term = Ui.choice(List.of(Plan.Term.values()), "Choose term", Object::toString);
        term.setId("plan-term");
        term.setValue(current == null ? Plan.Term.MONTHLY : current.term());
        TextField price = text("plan-fee", current == null ? "" : current.fee().toPlainString(),
                Money.fractionDigits(activeCurrency) == 0 ? "e.g. 1500" : "e.g. 1500");
        CheckBox offered = new CheckBox("Offer this plan for new subscriptions and renewals");
        offered.setId("plan-offered");
        offered.setSelected(current == null || current.offered());
        form(current == null ? "Create plan" : "Edit plan", "Plan changes apply to future subscriptions.",
                current == null ? "Create plan" : "Save changes", name, () -> {
                    String newName = name.getText();
                    Plan.Term newTerm = selected(term, "Choose a subscription term.");
                    BigDecimal newFee = Money.parseFee(price.getText(), activeCurrency, app.settings().locale());
                    UUID id = current == null ? null : current.id();
                    boolean available = offered.isSelected();
                    return () -> service().savePlan(id, newName, newTerm, newFee, available, activeCurrency);
                }, current == null ? "Plan created." : "Plan updated.",
                field("Plan name", name), Ui.row(12, field("Term", term), field("Fee in " + currencySym, price)), offered);
    }

    void membership(Member current) {
        List<Plan> plans = offeredPlans();
        List<Member> members = sortedMembers();
        if (plans.isEmpty() || members.isEmpty()) {
            detail("Start subscription", "A member and an offered plan are required.",
                    Ui.wrapped(members.isEmpty() ? "Register a member from the Members page."
                            : "Create or re-enable a plan from Memberships → Plans.", "muted"));
            return;
        }
        ComboBox<Member> member = Ui.choice(members, "Choose a member", value -> value.name() + "  ·  " + value.shortCode());
        member.setId("subscription-member");
        if (current != null) member.setValue(current);
        ComboBox<Plan> plan = planChoices(plans);
        DatePicker start = Ui.date(shell.today());
        start.setId("subscription-start");
        Label preview = Ui.wrapped("", "preview");
        Runnable refresh = () -> {
            try {
                preview.setText(termPreview(plan.getValue(), Ui.readDate(start)));
            } catch (GymException invalid) {
                preview.setText("Enter a valid start date to calculate expiry.");
            }
        };
        plan.valueProperty().addListener((property, old, value) -> refresh.run());
        start.getEditor().textProperty().addListener((property, old, value) -> refresh.run());
        refresh.run();
        form("Start subscription", "Set the member, plan and first day of access.",
                "Start subscription", member, () -> {
                    UUID memberId = selected(member, "Choose a member.").id();
                    UUID planId = selected(plan, "Choose a plan.").id();
                    LocalDate date = Ui.readDate(start);
                    return () -> service().startMembership(memberId, planId, date);
                }, "Subscription started.", field("Member", member), field("Plan", plan),
                field("Start date", start), preview);
    }

    void membershipDetails(Membership term, GymOverview view) {
        Payment paid = view.payment(term.id());
        Membership.Status status = view.status(term);
        VBox facts = new VBox(0,
                fact("Plan", term.planName() + " · " + term.term()),
                fact("Start", date(term.start())),
                fact("Expiry", date(term.end())),
                factChip("Status", status.toString(), RecordPages.statusColor(status)),
                fact("Fee", money(term.fee(), term.currencyCode())),
                factChip("Payment", paid == null ? "Unpaid" : paid.receiptNumber() + " · " + date(paid.paidOn()),
                        paid == null ? "chip-expiring" : "chip-active"));

        Dialog<ButtonType> dlg = createDetailDialog(view.memberName(term), "Subscription details", facts);
        FlowPane quick = detailActions();
        boolean memberExists = view.member(term.memberId()) != null;
        if (memberExists && view.terms(term.memberId()).getFirst().id().equals(term.id())) {
            quick.getChildren().add(detailAction(dlg, "Renew subscription", Glyph.RENEW, "", () -> renew(term)));
        }
        if (paid == null && memberExists) {
            quick.getChildren().add(detailAction(dlg, "Record payment", Glyph.PAYMENTS, "primary", () -> payment(term)));
        } else if (paid != null) {
            quick.getChildren().addAll(
                    detailAction(dlg, "Save PDF receipt", Glyph.PAYMENTS, "", () -> shell.receiptPdf(paid)),
                    detailAction(dlg, "Save text receipt", Glyph.EXPORT, "", () -> shell.receipt(paid)));
        }
        if (!quick.getChildren().isEmpty()) facts.getChildren().add(quick);
        dlg.show();
    }

    void renew(Membership term) {
        GymOverview view = overview();
        if (view.member(term.memberId()) == null || !view.terms(term.memberId()).getFirst().id().equals(term.id())) {
            detail("Renew subscription", "Select the latest term for an existing member.",
                    Ui.wrapped("A renewal starts after the most recent term, or today if it has expired.", "muted"));
            return;
        }
        List<Plan> plans = offeredPlans();
        if (plans.isEmpty()) {
            detail("Renew subscription", "No plans are currently offered.",
                    Ui.wrapped("Create or re-enable a plan from Memberships → Plans.", "muted"));
            return;
        }
        ComboBox<Plan> plan = planChoices(plans);
        plan.setValue(plans.stream().filter(candidate -> candidate.id().equals(term.planId())).findFirst().orElse(null));
        LocalDate begins = GymService.renewalStart(term, shell.today());
        Label preview = Ui.wrapped(termPreview(plan.getValue(), begins), "preview");
        plan.valueProperty().addListener((property, old, value) -> preview.setText(termPreview(value, begins)));
        form("Renew subscription", "Member: " + view.memberName(term), "Renew subscription", plan, () -> {
            UUID planId = selected(plan, "Choose a plan.").id();
            return () -> service().renewMembership(term.id(), planId);
        }, "Subscription renewed.", field("Plan", plan), fact("New start", date(begins)), preview);
    }

    void payment(Membership current) {
        GymOverview view = overview();
        List<Membership> unpaid = shell.data().memberships().stream()
                .filter(term -> view.member(term.memberId()) != null && view.payment(term.id()) == null)
                .sorted(Comparator.comparing(view::memberName).thenComparing(Membership::start)).toList();
        if (current != null && view.payment(current.id()) != null) {
            paymentDetails(view.payment(current.id()));
            return;
        }
        if (unpaid.isEmpty() || (current != null && !unpaid.contains(current))) {
            detail("Record membership fee", "No eligible unpaid subscriptions.",
                    Ui.wrapped("Select a subscription for an existing member. Each subscription can be paid once.", "muted"));
            return;
        }
        ComboBox<Membership> membership = Ui.choice(unpaid, "Choose an unpaid subscription",
                term -> view.memberName(term) + "  ·  " + term.planName() + "  ·  " + date(term.start()));
        membership.setId("payment-membership");
        if (current != null) membership.setValue(current);
        DatePicker paidOn = Ui.date(shell.today());
        paidOn.setId("payment-date");
        ComboBox<Payment.Method> method = Ui.choice(List.of(Payment.Method.values()), "Choose method", Object::toString);
        method.setId("payment-method");
        method.setValue(app.settings().paymentMethod());
        Label amount = Ui.wrapped(current == null ? "Choose a subscription to see the amount." : money(current.fee(), current.currencyCode()), "preview");
        membership.valueProperty().addListener((property, old, value) -> amount.setText(value == null
                ? "Choose a subscription to see the amount." : "Amount due  " + money(value.fee(), value.currencyCode())));
        if (current != null) amount.setText("Amount due  " + money(current.fee(), current.currencyCode()));
        form("Record membership fee", "Record a full fee received from the member.",
                "Save payment", current == null ? membership : method, () -> {
                    UUID id = selected(membership, "Choose an unpaid subscription.").id();
                    Payment.Method paidWith = selected(method, "Choose a payment method.");
                    LocalDate date = Ui.readDate(paidOn);
                    return () -> service().recordPayment(id, date, paidWith);
                }, "Payment recorded.", field("Subscription", membership), Ui.row(12, field("Paid on", paidOn), field("Method", method)),
                amount);
    }

    void paymentDetails(Payment payment) {
        VBox facts = new VBox(0,
                fact("Member", payment.memberName()),
                fact("Plan", payment.planName()),
                fact("Paid on", date(payment.paidOn())),
                fact("Method", payment.method().toString()),
                fact("Currency", payment.currencyCode()),
                fact("Amount", money(payment.amount(), payment.currencyCode())));
        Dialog<ButtonType> dlg = createDetailDialog(payment.receiptNumber(), "Recorded payment", facts);
        Button pdfBtn = Ui.button("Save PDF receipt", Glyph.PAYMENTS, "primary",
                () -> shell.receiptPdf(payment, dlg.getDialogPane().getScene().getWindow()));
        pdfBtn.setId("receipt-save-pdf");
        Button printBtn = Ui.button("Print receipt", Glyph.EXPORT, "secondary",
                () -> shell.printReceipt(payment, dlg.getDialogPane().getScene().getWindow()));
        printBtn.setId("receipt-print");
        Button txtBtn = Ui.button("Save text", null, "",
                () -> shell.receipt(payment, dlg.getDialogPane().getScene().getWindow()));
        txtBtn.setId("receipt-save-text");
        FlowPane quick = detailActions(pdfBtn, printBtn, txtBtn);
        facts.getChildren().add(quick);
        dlg.show();
    }

    void revenueAnalysis(RevenueReport report, YearMonth current) {
        Dialog<ButtonType> dialog = dialog("Revenue analysis", report.range().label());
        dialog.getDialogPane().setPrefWidth(760);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        Node chart = Revenue.chart(report, current, month -> {
            dialog.close();
            Platform.runLater(() -> monthRevenue(month));
        });
        StackPane chartFrame = new StackPane(chart);
        chartFrame.getStyleClass().add("analysis-chart");
        chartFrame.setPrefHeight(214);
        VBox body = new VBox(14, collectionTotals(report.totalsByCurrency(), report.paymentCount()), chartFrame,
                detailActions(detailAction(dialog, "Open Payments", Glyph.PAYMENTS, "primary",
                        () -> shell.showPayments(report.range()))));
        body.getStyleClass().add("dialog-content");
        dialog.getDialogPane().setContent(boundedBody(body));
        dialog.show();
    }

    void monthRevenue(RevenueReport.Month month) {
        String monthName = Formats.fullMonthYear(month.month());
        Dialog<ButtonType> dialog = dialog(monthName, "Monthly collections");
        DialogPane pane = dialog.getDialogPane();
        pane.setPrefWidth(690);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        RecordsTable<Payment> rows = new RecordsTable<>(month.payments(), "payments", "No payments this month",
                "Payment records appear here as fees are collected.");
        rows.columns(Ui.column("RECEIPT", 126, Payment::receiptNumber, value -> value, "primary-cell"),
                Ui.textColumn("MEMBER", 145, Payment::memberName),
                Ui.column("PAID ON", 100, Payment::paidOn, in.ironline.service.Formats::date, ""),
                Ui.column("AMOUNT", 105, p -> Formats.money(p.amount(), p.currencyCode()), value -> value, "numeric-cell"));
        java.util.function.Consumer<Payment> open = payment -> {
            dialog.close();
            Platform.runLater(() -> paymentDetails(payment));
        };
        rows.details(open);
        rows.mount(Ui.row(10, Ui.space(), rows.action("Details", null, "", open)), null);
        rows.setPrefHeight(39 + Math.min(5, Math.max(3, month.payments().size())) * 44 + 45);
        VBox body = new VBox(12, collectionTotals(month.totalsByCurrency(), month.payments().size()), rows,
                detailActions(detailAction(dialog, "Open Payments", Glyph.PAYMENTS, "primary",
                        () -> shell.showPayments(month.range()))));
        body.getStyleClass().add("dialog-content");
        pane.setContent(boundedBody(body));
        dialog.show();
    }

    private static HBox collectionTotals(java.util.Map<String, BigDecimal> totalsByCurrency, int count) {
        return Ui.row(14, Ui.label(Formats.moneyTotals(totalsByCurrency, Formats.activeSettings()), "analysis-amount"),
                Ui.label(count + (count == 1 ? " payment" : " payments"), "muted"));
    }

    void backups() {
        FileGymStore store = app.store();
        String wsLabel = app.demo() ? "Demo" : "Live";
        Dialog<ButtonType> dialog = dialog("Workspace backups",
                wsLabel + " workspace SQLite snapshots, integrity verification and restore");
        DialogPane pane = dialog.getDialogPane();
        pane.setPrefWidth(740);
        pane.getButtonTypes().add(ButtonType.CLOSE);

        GymData current = shell.data();
        VBox summary = new VBox(0,
                fact("Storage engine", "SQLite (Schema v" + FileGymStore.SCHEMA_VERSION + ")"),
                fact("Database file", store.databaseFile().toString()),
                fact("Records", current.members().size() + " members · "
                        + current.memberships().size() + " subscriptions · "
                        + current.payments().size() + " payments"),
                fact("Backups folder", store.backupDirectory().toString()));
        if (store.hasLegacyArchive()) {
            summary.getChildren().add(fact("Legacy archive", "legacy/" + store.legacyFile().getFileName() + " (preserved read-only)"));
        }

        List<BackupEntry> initialEntries;
        try {
            initialEntries = store.listBackups();
        } catch (IOException failure) {
            initialEntries = List.of();
        }

        DateTimeFormatter stampFmt = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss")
                .withZone(ZoneId.systemDefault());
        RecordsTable<BackupEntry> table = new RecordsTable<>(initialEntries, "backups",
                "No local backups yet", "Create a manual backup or export a copy onto another drive.");
        table.columns(
                Ui.column("CREATED", 185, BackupEntry::createdAt, stampFmt::format, "primary-cell"),
                Ui.column("TYPE", 92, e -> e.kind().label(), value -> value, ""),
                Ui.column("SIZE", 90, e -> formatBytes(e.bytes()), value -> value, "numeric-cell"),
                Ui.column("VERIFICATION", 180, e -> e.checksum().label(), value -> value, ""));
        table.setPrefHeight(260);

        Button createBtn = Ui.button("Create backup", Glyph.DISK, "primary", () -> app.run(() -> {
            app.requireOwnerOperation();
            var created = store.createBackup(BackupEntry.Kind.MANUAL);
            app.auditProtected("Backup created", created.file().getFileName().toString());
            return null;
        }, ignored -> {
            dialog.close();
            shell.notice("Verified backup created.", false);
            Platform.runLater(this::backups);
        }, message -> shell.notice("Backup failed. " + message, true)));
        createBtn.setId("create-backup-btn");

        Button exportBtn = Ui.button("Save copy…", Glyph.EXPORT, "secondary", () -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save verified workspace backup");
            Path defaultDir = Path.of(System.getProperty("user.home", "."));
            if (Files.isDirectory(defaultDir)) chooser.setInitialDirectory(defaultDir.toFile());
            chooser.setInitialFileName("gymstack-" + store.workspaceKind() + "-backup.db");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("GymStack SQLite backups (*.db)", "*.db"));
            File chosen = chooser.showSaveDialog(pane.getScene().getWindow());
            if (chosen == null) return;
            app.run(() -> {
                app.requireOwnerOperation();
                var exported = store.exportBackupCopy(chosen.toPath());
                app.auditProtected("Backup exported", exported.file().getFileName().toString());
                return exported;
            }, exported ->
                    shell.notice("Saved verified backup " + exported.file().getFileName(), false),
                    message -> shell.notice("Backup export failed. " + message, true));
        });

        Button fromFileBtn = Ui.button("Restore from file…", Glyph.ARROW_UP_RIGHT, "secondary", () -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose a GymStack backup to restore");
            if (Files.isDirectory(store.backupDirectory())) chooser.setInitialDirectory(store.backupDirectory().toFile());
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("GymStack SQLite backups (*.db)", "*.db"));
            File chosen = chooser.showOpenDialog(pane.getScene().getWindow());
            if (chosen == null) return;
            confirmRestoreBackup(dialog, chosen.toPath());
        });

        Button restoreSelected = table.action("Restore selected", Glyph.RENEW, "", entry ->
                confirmRestoreBackup(dialog, entry.file()));
        table.details(entry -> confirmRestoreBackup(dialog, entry.file()));
        table.mount(Ui.row(10, createBtn, exportBtn, fromFileBtn, Ui.space(), restoreSelected), null);

        VBox content = new VBox(12, summary, table);
        content.getStyleClass().add("dialog-content");
        pane.setContent(boundedBody(content));
        dialog.show();
    }

    private void confirmRestoreBackup(Dialog<?> ownerDialog, Path source) {
        FileGymStore.WorkspaceState previewState;
        try {
            previewState = app.store().validateBackup(source);
        } catch (IOException invalid) {
            detail("Backup cannot be restored", source.getFileName().toString(),
                    Ui.wrapped(invalid.getMessage(), "form-error"));
            return;
        }
        GymData preview = previewState.data();
        String wsLabel = app.demo() ? "Demo" : "Live";
        confirm("Restore " + wsLabel + " backup?",
                "A safety backup of your current " + wsLabel + " workspace will be created before replacing records and settings with:\n"
                        + source.getFileName() + "\n"
                        + preview.members().size() + " members · " + preview.memberships().size()
                        + " subscriptions · " + preview.payments().size() + " payments.",
                "Restore backup", () -> app.restoreWorkspaceBackup(source),
                wsLabel + " workspace restored.");
        if (ownerDialog != null && ownerDialog.isShowing()) ownerDialog.close();
    }

    static void startupRestoreDialog(GymApp app, boolean targetDemo) {
        FileGymStore recoveryStore = new FileGymStore(app.dataDirectory(), targetDemo);
        String wsLabel = targetDemo ? "Demo" : "Live";
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(app.stage());
        dialog.setTitle("Restore " + wsLabel + " backup — GymStack");
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(GymApp.STYLESHEET);
        pane.getStyleClass().add("gymstack-dialog");
        pane.setPrefWidth(680);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        VBox header = new VBox(5, Ui.wrapped("Restore " + wsLabel + " workspace", "dialog-title"),
                Ui.wrapped("Select a verified local snapshot or browse for an exported .db backup file.", "muted"));
        header.getStyleClass().add("header-panel");
        pane.setHeader(header);

        List<BackupEntry> entries;
        try {
            entries = recoveryStore.listBackups();
        } catch (IOException failure) {
            entries = List.of();
        }
        Label errorLbl = Ui.wrapped("", "form-error");
        DateTimeFormatter stampFmt = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss")
                .withZone(ZoneId.systemDefault());
        RecordsTable<BackupEntry> table = new RecordsTable<>(entries, "backups",
                "No local snapshots found", "Use Choose backup file… to select a saved .db backup.");
        table.columns(
                Ui.column("CREATED", 185, BackupEntry::createdAt, stampFmt::format, "primary-cell"),
                Ui.column("TYPE", 92, e -> e.kind().label(), value -> value, ""),
                Ui.column("SIZE", 90, e -> formatBytes(e.bytes()), value -> value, "numeric-cell"),
                Ui.column("VERIFICATION", 180, e -> e.checksum().label(), value -> value, ""));
        table.setPrefHeight(240);

        java.util.function.Consumer<Path> restoreFile = chosen -> {
            try {
                recoveryStore.validateBackup(chosen);
                errorLbl.setText("");
                app.restoreStartupBackup(targetDemo, chosen, dialog::close, errorLbl::setText);
            } catch (IOException invalid) {
                errorLbl.setText(invalid.getMessage());
            }
        };
        Button browse = Ui.button("Choose backup file…", Glyph.EXPORT, "secondary", () -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose a GymStack backup file");
            if (Files.isDirectory(recoveryStore.backupDirectory())) {
                chooser.setInitialDirectory(recoveryStore.backupDirectory().toFile());
            }
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("GymStack SQLite backups (*.db)", "*.db"));
            File chosen = chooser.showOpenDialog(pane.getScene().getWindow());
            if (chosen != null) restoreFile.accept(chosen.toPath());
        });
        Button restoreSelected = table.action("Restore selected", Glyph.RENEW, "primary",
                entry -> restoreFile.accept(entry.file()));
        table.details(entry -> restoreFile.accept(entry.file()));
        table.mount(Ui.row(10, browse, Ui.space(), restoreSelected), null);
        VBox body = new VBox(10, errorLbl, table);
        body.getStyleClass().add("dialog-content");
        pane.setContent(boundedBody(app, body));
        dialog.show();
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    void activityHistory() {
        Dialog<ButtonType> dialog = dialog("Activity history", "Recorded workspace activity");
        DialogPane pane = dialog.getDialogPane();
        pane.setPrefWidth(720);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        RecordsTable<Activity> rows = new RecordsTable<>(shell.data().activity(), "entries", "No activity recorded",
                "Registrations, allocations, subscriptions and fees will appear here.");
        rows.columns(Ui.column("DATE", 104, Activity::date, in.ironline.service.Formats::date, ""),
                Ui.column("ACTIVITY", 189, Activity::title, title -> title, "primary-cell"),
                Ui.textColumn("RECORD", 300, Activity::detail));
        java.util.function.Consumer<Activity> open = entry -> {
            dialog.close();
            Platform.runLater(() -> openActivity(entry));
        };
        rows.details(open);
        rows.mount(Ui.row(10, Ui.space(), rows.action("Open record", Glyph.ARROW_UP_RIGHT, "", open)), null);
        rows.setPrefHeight(355);
        VBox body = new VBox(rows);
        body.getStyleClass().add("dialog-content");
        pane.setContent(boundedBody(body));
        dialog.show();
    }

    void openActivity(Activity entry) {
        GymData data = shell.data();
        UUID id = entry.recordId();
        String detailText = entry.detail();
        if (entry.title().endsWith(" removed") && !entry.title().equals("Trainer allocation removed")) {
            detail("Record unavailable", entry.title(), Ui.wrapped(detailText + " was removed.", "muted"));
            return;
        }
        GymOverview view = overview();
        Runnable action = switch (entry.kind()) {
            case MEMBER -> linked(data.members(), id, Member::id, member -> member.name().equals(detailText),
                    member -> memberDetails(member, view));
            case TRAINER -> {
                if (entry.title().startsWith("Trainer allocat")) {
                    yield linked(data.members(), id, Member::id,
                            member -> entry.title().endsWith("removed") ? member.name().equals(detailText)
                                    : detailText.equals(member.name() + " · " + view.trainerName(member)),
                            member -> memberDetails(member, view));
                }
                yield linked(data.trainers(), id, Trainer::id, trainer -> trainer.name().equals(detailText),
                        trainer -> trainerDetails(trainer, view));
            }
            case MEMBERSHIP -> {
                if (entry.title().startsWith("Plan ")) {
                    yield linked(data.plans(), id, Plan::id,
                            item -> detailText.equals(item.name() + " · " + item.term()), this::plan);
                }
                yield linked(data.memberships(), id, Membership::id,
                        term -> detailText.equals(term.memberName() + " · " + term.planName()),
                        term -> membershipDetails(term, view));
            }
            case PAYMENT -> linked(data.payments(), id, Payment::id,
                    payment -> detailText.equals(payment.memberName() + " · " + payment.planName()),
                    this::paymentDetails);
        };
        if (action != null) action.run();
        else detail("Record unavailable", entry.title(), Ui.wrapped(detailText
                + "\nThe original record is missing or cannot be identified from this activity entry.", "muted"));
    }

    private static <T> Runnable linked(List<T> records, UUID id, java.util.function.Function<T, UUID> key,
                                       java.util.function.Predicate<T> legacyMatch, java.util.function.Consumer<T> action) {
        List<T> matches = records.stream().filter(record -> id == null ? legacyMatch.test(record) : id.equals(key.apply(record)))
                .limit(2).toList();
        return matches.size() == 1 ? () -> action.accept(matches.getFirst()) : null;
    }

    void confirm(String title, String description, String action, Work work, String success) {
        confirm(title, description, action, work, success, () -> {});
    }

    void confirm(String title, String description, String action, Work work, String success, Runnable afterSave) {
        actionable(title, description, action, null, () -> work, success, afterSave, true);
    }

    private void form(String title, String description, String action, Node initial,
                      Prepare prepare, String success, Node... fields) {
        actionable(title, description, action, initial, prepare, success, () -> {}, false, fields);
    }

    private void actionable(String title, String description, String action, Node initial,
                            Prepare prepare, String success, Runnable afterSave, boolean destructive, Node... fields) {
        Dialog<ButtonType> dialog = dialog(title, description);
        DialogPane pane = dialog.getDialogPane();
        ButtonType submit = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().setAll(ButtonType.CANCEL, submit);
        Button save = (Button) pane.lookupButton(submit);
        Button cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
        save.setId("dialog-submit");
        cancel.setId("dialog-cancel");
        save.getStyleClass().add(destructive ? "danger" : "primary");
        if (destructive) {
            save.setDefaultButton(false);
            cancel.setDefaultButton(true);
        }
        Label error = Ui.wrapped("", "form-error");
        error.setId("form-error");
        error.setFocusTraversable(true);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());
        VBox body = new VBox(12, fields);
        body.getChildren().addFirst(error);
        body.getStyleClass().add("dialog-content");
        ScrollPane content = boundedBody(body);
        if (fields.length == 0) {
            content.visibleProperty().bind(error.visibleProperty());
            content.managedProperty().bind(content.visibleProperty());
        }
        pane.setContent(content);
        boolean[] pending = {false};
        dialog.setOnCloseRequest(event -> { if (pending[0]) event.consume(); });
        dialog.setOnShown(event -> {
            WindowsCaption.style(dialog.getTitle());
            Platform.runLater(() -> {
                placeDialog(dialog);
                (initial == null ? cancel : initial).requestFocus();
            });
        });
        save.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (pending[0]) return;
            Work work;
            try {
                work = prepare.capture();
            } catch (GymException invalid) {
                showError(dialog, error, content, invalid.getMessage());
                return;
            }
            error.setText("");
            pane.setDisable(true);
            pending[0] = true;
            app.run(() -> {
                work.run();
                return null;
            }, ignored -> {
                pending[0] = false;
                dialog.setResult(submit);
                dialog.close();
                afterSave.run();
                shell.refresh();
                shell.notice(success, false);
            }, message -> {
                pending[0] = false;
                pane.setDisable(false);
                showError(dialog, error, content, message);
                shell.notice("Action needs attention.", true);
            });
        });
        dialog.show();
    }

    private static void showError(Dialog<?> dialog, Label error, ScrollPane content, String message) {
        error.setText(message);
        placeDialog(dialog);
        content.setVvalue(0);
        error.requestFocus();
    }

    private Dialog<ButtonType> dialog(String title, String subtitle) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(app.stage());
        dialog.setTitle(title + " — GymStack");
        DialogPane pane = dialog.getDialogPane();
        dialog.setOnShown(event -> {
            WindowsCaption.style(dialog.getTitle());
            Platform.runLater(() -> placeDialog(dialog));
        });
        pane.getStylesheets().add(GymApp.STYLESHEET);
        pane.getStyleClass().add("gymstack-dialog");
        double width = Math.min(DIALOG_WIDTH, ownerBounds(app.stage()).getWidth() - 24);
        pane.setMinWidth(width);
        pane.setPrefWidth(width);
        VBox heading = new VBox(5, Ui.wrapped(title, "dialog-title"), Ui.wrapped(subtitle, "muted"));
        heading.getStyleClass().add("header-panel");
        pane.setHeader(heading);
        return dialog;
    }

    private Dialog<ButtonType> createDetailDialog(String title, String subtitle, Node content) {
        Dialog<ButtonType> dialog = dialog(title, subtitle);
        DialogPane pane = dialog.getDialogPane();
        pane.getButtonTypes().add(ButtonType.CLOSE);
        pane.lookupButton(ButtonType.CLOSE).getStyleClass().add("secondary");
        VBox body = new VBox(12, content);
        body.getStyleClass().add("dialog-content");
        pane.setContent(boundedBody(body));
        return dialog;
    }

    private void detail(String title, String subtitle, Node content) {
        createDetailDialog(title, subtitle, content).show();
    }

    private ScrollPane boundedBody(VBox body) {
        return boundedBody(app, body);
    }

    private static ScrollPane boundedBody(GymApp app, VBox body) {
        double maxBodyHeight = Math.max(120, ownerBounds(app.stage()).getHeight() - 218);
        ScrollPane scroll = new ScrollPane(body) {
            @Override protected double computePrefHeight(double width) {
                return Math.min(maxBodyHeight, body.prefHeight(width > 0 ? width : DIALOG_WIDTH - 4));
            }
        };
        scroll.setFitToWidth(true);
        scroll.setMinHeight(Region.USE_PREF_SIZE);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("dialog-scroll");
        Ui.keepViewportLive(scroll);
        return scroll;
    }

    private static Rectangle2D ownerBounds(javafx.stage.Window owner) {
        double centerX = owner.getX() + owner.getWidth() / 2;
        double centerY = owner.getY() + owner.getHeight() / 2;
        return Screen.getScreensForRectangle(centerX, centerY, 1, 1).stream().findFirst()
                .orElse(Screen.getPrimary()).getVisualBounds();
    }

    private static void placeDialog(Dialog<?> dialog) {
        if (!dialog.isShowing()) return;
        var window = dialog.getDialogPane().getScene().getWindow();
        var owner = dialog.getOwner();
        var bounds = ownerBounds(owner);
        window.sizeToScene();
        double x = owner.getX() + (owner.getWidth() - window.getWidth()) / 2;
        double y = owner.getY() + (owner.getHeight() - window.getHeight()) / 2;
        window.setX(Math.clamp(x, bounds.getMinX(), Math.max(bounds.getMinX(), bounds.getMaxX() - window.getWidth())));
        window.setY(Math.clamp(y, bounds.getMinY(), Math.max(bounds.getMinY(), bounds.getMaxY() - window.getHeight())));
    }

    private static FlowPane detailActions(Button... buttons) {
        FlowPane actions = new FlowPane(8, 8, buttons);
        actions.getStyleClass().add("detail-actions");
        return actions;
    }

    private static Button detailAction(Dialog<ButtonType> dlg, String label, Glyph icon, String style, Runnable action) {
        return Ui.button(label, icon, style, () -> {
            dlg.close();
            Platform.runLater(action);
        });
    }

    private static VBox field(String title, Control control) {
        Label label = Ui.label(title, "field-label");
        label.setLabelFor(control);
        VBox field = new VBox(5, label, control);
        field.setMinWidth(0);
        field.setFillWidth(true);
        HBox.setHgrow(field, Priority.ALWAYS);
        return field;
    }

    private static TextField text(String id, String value, String prompt) {
        TextField field = Ui.field(value, prompt);
        field.setId(id);
        return field;
    }

    private static HBox fact(String title, String value) {
        Label key = Ui.label(title, "muted");
        key.setMinWidth(128);
        Label display = Ui.wrapped(value, "detail-value");
        display.setMinWidth(0);
        HBox.setHgrow(display, Priority.ALWAYS);
        HBox line = Ui.row(12, key, display);
        line.getStyleClass().add("detail-line");
        return line;
    }

    private static HBox factChip(String title, String value, String chipStyle) {
        Label key = Ui.label(title, "muted");
        key.setMinWidth(128);
        Label chip = Ui.label(value, "chip");
        chip.getStyleClass().add(chipStyle);
        HBox line = Ui.row(12, key, chip);
        line.getStyleClass().add("detail-line");
        return line;
    }

    private static VBox list(String title, List<String> values) {
        Node content = Ui.wrapped("No assigned members.", "muted");
        if (!values.isEmpty()) {
            ListView<String> items = new ListView<>();
            items.getItems().setAll(values);
            items.setPrefHeight(Math.min(153, 30 * values.size() + 4));
            items.setFixedCellSize(30);
            items.setAccessibleText(title);
            content = items;
        }
        VBox section = new VBox(8, Ui.label(title, "field-label"), content);
        section.getStyleClass().add("detail-list");
        return section;
    }

    private ComboBox<Plan> planChoices(List<Plan> plans) {
        ComboBox<Plan> menu = Ui.choice(plans, "Choose a plan",
                value -> value.name() + "  ·  " + value.term() + "  ·  " + money(value.fee(), value.currencyCode()));
        menu.setId("subscription-plan");
        return menu;
    }

    private static String termPreview(Plan plan, LocalDate start) {
        if (plan == null || start == null) return "Choose a plan and date to see the fee and expiry.";
        if (start.getYear() < 1900 || start.getYear() > 9998) return "Enter a year between 1900 and 9998.";
        return money(plan.fee(), plan.currencyCode()) + " total  ·  Expires " + date(Membership.expiryFor(start, plan.term()));
    }

    private List<Member> sortedMembers() {
        return shell.data().members().stream().sorted(Comparator.comparing(Member::name)).toList();
    }

    private List<Trainer> sortedTrainers() {
        return shell.data().trainers().stream().sorted(Comparator.comparing(Trainer::name)).toList();
    }

    private List<Plan> offeredPlans() {
        return shell.data().plans().stream().filter(Plan::offered).sorted(Comparator.comparing(Plan::name)).toList();
    }

    private GymOverview overview() { return new GymOverview(shell.data(), shell.today()); }
    private GymService service() { return app.service(); }

    private static <T> T selected(ComboBox<T> choice, String error) throws GymException {
        T value = choice.getValue();
        if (value == null) throw new GymException(error);
        return value;
    }

    @FunctionalInterface interface Work { void run() throws GymException, IOException; }
    @FunctionalInterface private interface Prepare { Work capture() throws GymException; }
    private record TrainerOption(UUID id, String title) {}
}
