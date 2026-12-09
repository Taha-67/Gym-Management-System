package in.ironline.ui;

import in.ironline.model.*;
import in.ironline.service.Formats;
import in.ironline.service.GymOverview;
import in.ironline.service.GymService;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static in.ironline.service.Formats.date;
import static in.ironline.service.Formats.money;

final class Forms {
    private final GymApp app;
    private final Shell shell;

    Forms(GymApp app, Shell shell) {
        this.app = app;
        this.shell = shell;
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
        VBox facts = new VBox(0, fact("Member ID", member.shortCode()), fact("Phone", member.phone()),
                fact("Email", member.email().isBlank() ? "—" : member.email()), fact("Joined", date(member.joinedOn())),
                fact("Trainer", overview.trainerName(member)), fact("Membership status", overview.status(member).toString()));
        if (membership != null) {
            facts.getChildren().addAll(fact("Membership", membership.planName() + " · " + membership.term()),
                    fact("Current term", date(membership.start()) + " to " + date(membership.end())));
        }
        List<Membership> terms = overview.terms(member.id());
        if (terms.size() > 1) {
            facts.getChildren().add(list("Subscription history", terms.stream()
                    .map(term -> term.planName() + "  ·  " + date(term.start()) + " to " + date(term.end())).toList()));
        }
        detail(member.name(), "Member profile", facts);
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
        detail(trainer.name(), "Trainer roster", new VBox(0, fact("Trainer ID", trainer.shortCode()),
                fact("Specialty", trainer.specialty()), fact("Phone", trainer.phone()),
                fact("Availability", (trainer.capacity() - members.size()) + " places open · " + members.size()
                        + " of " + trainer.capacity() + " assigned"),
                list("Assigned members", members.stream().map(member -> member.name() + "  ·  " + member.shortCode()).toList())));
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
        TextField name = text("plan-name", current == null ? "" : current.name(), "Plan name");
        ComboBox<Plan.Term> term = Ui.choice(List.of(Plan.Term.values()), "Choose term", Object::toString);
        term.setId("plan-term");
        term.setValue(current == null ? Plan.Term.MONTHLY : current.term());
        TextField price = text("plan-fee", current == null ? "" : current.fee().toPlainString(), "e.g. 1500");
        CheckBox offered = new CheckBox("Offer this plan for new subscriptions and renewals");
        offered.setId("plan-offered");
        offered.setSelected(current == null || current.offered());
        form(current == null ? "Create plan" : "Edit plan", "Plan changes apply to future subscriptions.",
                current == null ? "Create plan" : "Save changes", name, () -> {
                    String newName = name.getText();
                    Plan.Term newTerm = selected(term, "Choose a subscription term.");
                    BigDecimal newFee;
                    try {
                        String value = price.getText().strip();
                        if (!value.matches("[0-9]{1,7}(\\.[0-9]{1,2})?")) throw new NumberFormatException();
                        newFee = new BigDecimal(value);
                    } catch (NumberFormatException invalid) {
                        throw new GymException("Enter a fee in rupees with up to two decimal digits, such as 1500.50.");
                    }
                    UUID id = current == null ? null : current.id();
                    boolean available = offered.isSelected();
                    return () -> service().savePlan(id, newName, newTerm, newFee, available);
                }, current == null ? "Plan created." : "Plan updated.",
                field("Plan name", name), Ui.row(12, field("Term", term), field("Fee in ₹", price)), offered);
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
        detail(view.memberName(term), "Subscription", new VBox(0,
                fact("Plan", term.planName() + " · " + term.term()),
                fact("Start", date(term.start())), fact("Expiry", date(term.end())),
                fact("Status", view.status(term).toString()), fact("Fee", money(term.fee())),
                fact("Payment", paid == null ? "Unpaid" : paid.receiptNumber() + "  ·  " + date(paid.paidOn()))));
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
        Label amount = Ui.wrapped(current == null ? "Choose a subscription to see the amount." : money(current.fee()), "preview");
        membership.valueProperty().addListener((property, old, value) -> amount.setText(value == null
                ? "Choose a subscription to see the amount." : "Amount due  " + money(value.fee())));
        if (current != null) amount.setText("Amount due  " + money(current.fee()));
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
        detail(payment.receiptNumber(), "Recorded payment", new VBox(0,
                fact("Member", payment.memberName()), fact("Plan", payment.planName()),
                fact("Paid on", date(payment.paidOn())), fact("Method", payment.method().toString()),
                fact("Amount", money(payment.amount()))));
    }

    void confirm(String title, String description, String action, Work work, String success) {
        actionable(title, description, action, null, () -> work, success, true);
    }

    private void form(String title, String description, String action, Node initial,
                      Prepare prepare, String success, Node... fields) {
        actionable(title, description, action, initial, prepare, success, false, fields);
    }

    private void actionable(String title, String description, String action, Node initial,
                            Prepare prepare, String success, boolean destructive, Node... fields) {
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
        body.getChildren().add(error);
        body.getStyleClass().add("dialog-content");
        pane.setContent(body);
        boolean[] pending = {false};
        dialog.setOnCloseRequest(event -> { if (pending[0]) event.consume(); });
        dialog.setOnShown(event -> Platform.runLater((initial == null ? cancel : initial)::requestFocus));
        save.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (pending[0]) return;
            Work work;
            try {
                work = prepare.capture();
            } catch (GymException invalid) {
                showError(error, invalid.getMessage());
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
                shell.refresh();
                shell.notice(success, false);
            }, message -> {
                pending[0] = false;
                pane.setDisable(false);
                showError(error, message);
                shell.notice("Action needs attention.", true);
            });
        });
        dialog.show();
    }

    private static void showError(Label error, String message) {
        error.setText(message);
        error.requestFocus();
    }

    private Dialog<ButtonType> dialog(String title, String subtitle) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(app.stage());
        dialog.setTitle(title + " — Ironline");
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(GymApp.STYLESHEET);
        pane.getStyleClass().add("ironline-dialog");
        pane.setPrefWidth(492);
        VBox heading = new VBox(6, Ui.wrapped(title, "dialog-title"), Ui.wrapped(subtitle, "muted"));
        heading.getStyleClass().add("header-panel");
        pane.setHeader(heading);
        return dialog;
    }

    private void detail(String title, String subtitle, Node content) {
        Dialog<ButtonType> dialog = dialog(title, subtitle);
        DialogPane pane = dialog.getDialogPane();
        pane.getButtonTypes().add(ButtonType.CLOSE);
        VBox body = new VBox(12, content);
        body.getStyleClass().add("dialog-content");
        pane.setContent(body);
        dialog.show();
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
        key.setMinWidth(124);
        Label display = Ui.wrapped(value, "emphasis");
        HBox line = Ui.row(12, key, display);
        line.getStyleClass().add("detail-line");
        return line;
    }

    private static VBox list(String title, List<String> values) {
        Node content = Ui.wrapped("No assigned members.", "muted");
        if (!values.isEmpty()) {
            ListView<String> items = new ListView<>();
            items.getItems().setAll(values);
            items.setPrefHeight(Math.min(153, 28 * values.size() + 4));
            items.setFixedCellSize(28);
            items.setAccessibleText(title);
            content = items;
        }
        VBox section = new VBox(8, Ui.label(title, "field-label"), content);
        section.getStyleClass().add("detail-list");
        return section;
    }

    private ComboBox<Plan> planChoices(List<Plan> plans) {
        ComboBox<Plan> menu = Ui.choice(plans, "Choose a plan",
                value -> value.name() + "  ·  " + value.term() + "  ·  " + money(value.fee()));
        menu.setId("subscription-plan");
        return menu;
    }

    private static String termPreview(Plan plan, LocalDate start) {
        if (plan == null || start == null) return "Choose a plan and date to see the fee and expiry.";
        if (start.getYear() < 1900 || start.getYear() > 9998) return "Enter a year between 1900 and 9998.";
        return money(plan.fee()) + " total  ·  Expires " + date(Membership.expiryFor(start, plan.term()));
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
