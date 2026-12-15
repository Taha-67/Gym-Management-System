package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.GymStore;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static in.ironline.model.Activity.Kind.*;

public final class GymService {
    public enum AccessScope { FRONT_DESK, OWNER }

    @FunctionalInterface
    public interface AccessGuard {
        void requireAccess(AccessScope scope) throws GymException, IOException;
    }

    private static final int ACTIVITY_LIMIT = 50;

    private final GymStore store;
    private final Clock clock;
    private final Supplier<WorkspaceSettings> settingsSupplier;
    private volatile AccessGuard accessGuard = scope -> {};
    private volatile GymData data;

    public GymService(GymStore store, Clock clock, GymData initial) throws IOException {
        this(store, clock, initial, () -> WorkspaceSettings.defaults(false));
    }

    public GymService(GymStore store, Clock clock, GymData initial, Supplier<WorkspaceSettings> settingsSupplier) throws IOException {
        this.store = store;
        this.clock = clock;
        this.settingsSupplier = settingsSupplier == null ? () -> WorkspaceSettings.defaults(false) : settingsSupplier;
        GymData saved = store.load();
        if (saved == null) store.save(initial);
        data = saved == null ? initial : saved;
    }

    public void setAccessGuard(AccessGuard accessGuard) {
        this.accessGuard = accessGuard == null ? scope -> {} : accessGuard;
    }

    public GymData data() { return data; }
    public WorkspaceSettings settings() {
        WorkspaceSettings current = settingsSupplier.get();
        return current == null ? WorkspaceSettings.defaults(false) : current;
    }
    public LocalDate today() { return LocalDate.now(clock.withZone(settings().zoneId())); }

    public void saveMember(String name, String phone, String email) throws GymException, IOException {
        saveMember(null, name, phone, email);
    }

    public void saveMember(UUID id, String name, String phone, String email) throws GymException, IOException {
        String cleanName = required(name, "Name", 60);
        String cleanPhone = phone(phone);
        String cleanEmail = email == null ? "" : email.trim();
        if (!cleanEmail.isEmpty() && (cleanEmail.length() > 90
                || !cleanEmail.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) {
            throw new GymException("Enter a valid email address or leave it blank.");
        }
        change(draft -> {
            if (draft.members.stream().anyMatch(member -> member.phone().equals(cleanPhone) && !member.id().equals(id))) {
                throw new GymException("This phone number already belongs to a member.");
            }
            Member saved;
            if (id == null) {
                saved = new Member(cleanName, cleanPhone, cleanEmail, today());
                draft.members.add(saved);
            }
            else {
                Member member = member(draft, id);
                saved = member.withContact(cleanName, cleanPhone, cleanEmail);
                draft.members.set(draft.members.indexOf(member), saved);
            }
            draft.log(MEMBER, id == null ? "Member registered" : "Member updated", cleanName, saved.id());
        });
    }

    public void removeMember(UUID id) throws GymException, IOException {
        change(AccessScope.OWNER, draft -> {
            Member member = member(draft, id);
            draft.members.remove(member);
            draft.log(MEMBER, "Member removed", member.name(), id);
        });
    }

    public void saveTrainer(UUID id, String name, String phone, String specialty, int capacity)
            throws GymException, IOException {
        String cleanName = required(name, "Name", 60);
        String cleanPhone = phone(phone);
        String cleanSpecialty = required(specialty, "Specialty", 45);
        if (capacity < 1 || capacity > 100) throw new GymException("Trainer capacity must be between 1 and 100.");
        change(AccessScope.OWNER, draft -> {
            if (draft.trainers.stream().anyMatch(trainer -> trainer.phone().equals(cleanPhone) && !trainer.id().equals(id))) {
                throw new GymException("This phone number already belongs to a trainer.");
            }
            Trainer saved;
            if (id == null) {
                saved = new Trainer(cleanName, cleanPhone, cleanSpecialty, capacity);
                draft.trainers.add(saved);
            }
            else {
                Trainer trainer = trainer(draft, id);
                if (assigned(draft, id) > capacity) {
                    throw new GymException("Unassign members before reducing capacity below their current count.");
                }
                saved = trainer.withDetails(cleanName, cleanPhone, cleanSpecialty, capacity);
                draft.trainers.set(draft.trainers.indexOf(trainer), saved);
            }
            draft.log(TRAINER, id == null ? "Trainer added" : "Trainer updated", cleanName, saved.id());
        });
    }

    public void removeTrainer(UUID id) throws GymException, IOException {
        change(AccessScope.OWNER, draft -> {
            Trainer trainer = trainer(draft, id);
            for (int index = 0; index < draft.members.size(); index++) {
                Member member = draft.members.get(index);
                if (id.equals(member.trainerId())) draft.members.set(index, member.withTrainer(null));
            }
            draft.trainers.remove(trainer);
            draft.log(TRAINER, "Trainer removed", trainer.name(), id);
        });
    }

    public void allocateTrainer(UUID memberId, UUID trainerId) throws GymException, IOException {
        change(draft -> {
            Member member = member(draft, memberId);
            if (java.util.Objects.equals(trainerId, member.trainerId())) {
                throw new GymException("This member already has the selected allocation.");
            }
            Trainer trainer = trainerId == null ? null : trainer(draft, trainerId);
            if (trainer != null && assigned(draft, trainerId) >= trainer.capacity()) {
                throw new GymException("This trainer has no available places.");
            }
            draft.members.set(draft.members.indexOf(member), member.withTrainer(trainerId));
            draft.log(TRAINER, trainer == null ? "Trainer allocation removed" : "Trainer allocated",
                    trainer == null ? member.name() : member.name() + " · " + trainer.name(), member.id());
        });
    }

    public void savePlan(UUID id, String name, Plan.Term term, BigDecimal fee, boolean offered)
            throws GymException, IOException {
        savePlan(id, name, term, fee, offered, settings().currencyCode());
    }

    public void savePlan(UUID id, String name, Plan.Term term, BigDecimal fee, boolean offered, String currencyCode)
            throws GymException, IOException {
        String cleanName = required(name, "Plan name", 40);
        String normalizedCurrency = Money.normalizeCurrency(currencyCode);
        BigDecimal cleanFee = money(fee, normalizedCurrency);
        if (term == null) throw new GymException("Select a subscription term.");
        change(AccessScope.OWNER, draft -> {
            if (draft.plans.stream().anyMatch(plan -> plan.name().equalsIgnoreCase(cleanName)
                    && plan.term() == term && !plan.id().equals(id))) {
                throw new GymException("A plan with this name and term already exists.");
            }
            Plan plan = new Plan(id == null ? UUID.randomUUID() : id, cleanName, term, cleanFee, offered, normalizedCurrency);
            if (id == null) draft.plans.add(plan);
            else {
                Plan previous = plan(draft, id);
                draft.plans.set(draft.plans.indexOf(previous), plan);
            }
            draft.log(MEMBERSHIP, id == null ? "Plan added" : "Plan updated", cleanName + " · " + term, plan.id());
        });
    }

    public void startMembership(UUID memberId, UUID planId, LocalDate start) throws GymException, IOException {
        startMembership(memberId, planId, start, BigDecimal.ZERO, "");
    }

    public void startMembership(UUID memberId, UUID planId, LocalDate start, BigDecimal discount, String actor)
            throws GymException, IOException {
        change(discountScope(discount), draft ->
                addTerm(draft, member(draft, memberId), plan(draft, planId), start, false, actor, discount));
    }

    public void renewMembership(UUID membershipId, UUID planId) throws GymException, IOException {
        renewMembership(membershipId, planId, "");
    }

    public void renewMembership(UUID membershipId, UUID planId, String actor) throws GymException, IOException {
        renewMembership(membershipId, planId, BigDecimal.ZERO, actor);
    }

    public void renewMembership(UUID membershipId, UUID planId, BigDecimal discount, String actor)
            throws GymException, IOException {
        change(discountScope(discount), draft -> {
            Membership previous = membership(draft, membershipId);
            Member member = member(draft, previous.memberId());
            Membership latest = draft.memberships.stream().filter(term -> term.memberId().equals(member.id()))
                    .max(Comparator.comparing(Membership::start)).orElseThrow();
            if (!latest.id().equals(previous.id())) {
                throw new GymException("Select this member’s latest membership to renew.");
            }
            addTerm(draft, member, plan(draft, planId), renewalStart(latest, today()), true, actor, discount);
        });
    }

    public void freezeMembership(UUID membershipId, LocalDate from, LocalDate through)
            throws GymException, IOException {
        change(AccessScope.OWNER, draft -> {
            Membership term = membership(draft, membershipId);
            member(draft, term.memberId());
            if (from == null || through == null || from.isBefore(today()) || from.isBefore(term.start())
                    || through.isBefore(from) || through.isAfter(term.accessEnd())) {
                throw new GymException("Choose freeze dates from today within the term's remaining access period.");
            }
            if (term.holds().stream().anyMatch(hold -> !hold.through().isBefore(from) && !hold.from().isAfter(through))) {
                throw new GymException("These dates overlap an existing freeze.");
            }
            draft.memberships.set(draft.memberships.indexOf(term), term.withHold(new Membership.Hold(from, through)));
            draft.log(MEMBERSHIP, "Subscription frozen", term.memberName() + " · " + from + " to " + through, term.id());
        });
    }

    public void cancelMembership(UUID membershipId) throws GymException, IOException {
        change(AccessScope.OWNER, draft -> {
            Membership term = membership(draft, membershipId);
            member(draft, term.memberId());
            LocalDate effective = today();
            if (term.cancelledOn() != null || effective.isAfter(term.end())) {
                throw new GymException("This subscription is already cancelled or expired.");
            }
            draft.memberships.set(draft.memberships.indexOf(term), term.cancelled(effective));
            draft.log(MEMBERSHIP, "Subscription cancelled", term.memberName() + " · " + effective, term.id());
        });
    }

    public static LocalDate renewalStart(Membership previous, LocalDate today) {
        return previous.accessEnd().isBefore(today) ? today : previous.accessEnd().plusDays(1);
    }

    private static AccessScope discountScope(BigDecimal discount) {
        return discount != null && discount.signum() != 0 ? AccessScope.OWNER : AccessScope.FRONT_DESK;
    }

    private void addTerm(Draft draft, Member member, Plan plan, LocalDate start, boolean renewal,
                         String actor, BigDecimal requestedDiscount) throws GymException {
        BigDecimal discount = Money.validateFee(requestedDiscount, plan.currencyCode());
        if (discount.compareTo(plan.fee()) > 0) throw new GymException("Discount cannot exceed the plan fee.");
        if (discount.signum() > 0) required(actor, "Owner", 100);
        if (!plan.offered()) throw new GymException("Choose a plan that is currently offered.");
        if (start == null || start.isBefore(member.joinedOn()) || start.isAfter(today().plusYears(10))) {
            throw new GymException("Choose a start date between the member’s joining date and ten years from today.");
        }
        LocalDate end = Membership.expiryFor(start, plan.term());
        boolean overlaps = draft.memberships.stream().anyMatch(term -> term.memberId().equals(member.id())
                && !term.accessEnd().isBefore(term.start()) && !term.accessEnd().isBefore(start) && !term.start().isAfter(end));
        if (overlaps) throw new GymException("These dates overlap the member’s existing membership. Use Renew to extend it.");
        Membership added = new Membership(UUID.randomUUID(), member.id(), member.name(),
                plan.id(), plan.name(), plan.term(), plan.fee().subtract(discount), start, end, plan.currencyCode(),
                List.of(), null, discount);
        draft.memberships.add(added);
        draft.log(MEMBERSHIP, renewal ? "Membership renewed" : "Membership created",
                member.name() + " · " + plan.name()
                        + (discount.signum() == 0 ? "" : " · Discount " + discount.toPlainString() + " " + plan.currencyCode())
                        + (actor.isBlank() ? "" : " · " + actor), added.id());
    }

    public void recordPayment(UUID membershipId, LocalDate date, Payment.Method method)
            throws GymException, IOException {
        recordPayment(membershipId, date, method, null);
    }

    public void recordPayment(UUID membershipId, LocalDate date, Payment.Method method, BigDecimal requestedAmount)
            throws GymException, IOException {
        change(draft -> {
            Membership membership = membership(draft, membershipId);
            Member member = member(draft, membership.memberId());
            if (date == null || date.isAfter(today()) || date.isBefore(member.joinedOn())) {
                throw new GymException("Enter a payment date between the member’s joining date and today.");
            }
            if (method == null) throw new GymException("Select a payment method.");
            BigDecimal collected = draft.payments.stream()
                    .filter(payment -> payment.membershipId().equals(membershipId))
                    .map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal balance = membership.fee().subtract(collected);
            if (balance.signum() <= 0) throw new GymException("This subscription has no balance due.");
            BigDecimal amount = requestedAmount == null ? balance : requestedAmount;
            if (amount.signum() <= 0 || amount.compareTo(balance) > 0) {
                throw new GymException("Enter a positive amount up to the outstanding balance.");
            }
            try {
                amount = amount.setScale(Money.fractionDigits(membership.currencyCode()),
                        java.math.RoundingMode.UNNECESSARY);
            } catch (ArithmeticException invalid) {
                throw new GymException("Enter a payment amount in valid units for " + membership.currencyCode() + ".");
            }
            WorkspaceSettings currentSettings = settings();
            Map<String, Integer> highWater = store.receiptHighWaterMarks();
            String receiptNo = nextReceiptNumber(draft.payments, highWater, currentSettings, date);
            ReceiptSnapshot snapshot = ReceiptSnapshot.capture(currentSettings, member, membership);
            Payment payment = new Payment(UUID.randomUUID(), membershipId, member.name(),
                    membership.planName(), amount, date, method, membership.currencyCode(), receiptNo, snapshot);
            draft.payments.add(payment);
            draft.log(PAYMENT, "Payment recorded", member.name() + " · " + membership.planName(), payment.id());
        });
    }

    public void adjustPayment(UUID originalId, Payment.AdjustmentKind kind, BigDecimal amount, String reason,
                              String actor) throws GymException, IOException {
        change(AccessScope.OWNER, draft -> {
            Payment original = draft.payments.stream().filter(payment -> payment.id().equals(originalId))
                    .filter(payment -> payment.adjustment() == null).findFirst()
                    .orElseThrow(() -> new GymException("Choose an original payment receipt."));
            if (kind == null) throw new GymException("Select refund or correction.");
            String explanation = required(reason, "Reason", 180);
            String recordedBy = required(actor, "Owner", 100);
            LocalDate date = today();
            if (date.isBefore(original.paidOn())) throw new GymException("Check the workspace date before recording an adjustment.");
            BigDecimal prior = draft.payments.stream().filter(payment -> payment.adjustment() != null
                            && originalId.equals(payment.adjustment().originalId()))
                    .map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal reduction = Money.validateFee(amount, original.currencyCode());
            if (reduction.signum() <= 0 || reduction.compareTo(original.amount().add(prior)) > 0) {
                throw new GymException("Enter a positive amount up to the remaining value of the original receipt.");
            }
            WorkspaceSettings current = settings();
            String receipt = nextReceiptNumber(draft.payments, store.receiptHighWaterMarks(), current, date);
            Payment.Adjustment adjustment = new Payment.Adjustment(originalId, original.receiptNumber(),
                    kind, explanation, recordedBy);
            Payment entry = new Payment(UUID.randomUUID(), original.membershipId(), original.memberName(),
                    original.planName(), reduction.negate(), date, original.method(), original.currencyCode(),
                    receipt, original.receiptSnapshot(), adjustment);
            draft.payments.add(entry);
            draft.log(PAYMENT, kind + " recorded", receipt + " · " + original.receiptNumber() + " · " + recordedBy, entry.id());
        });
    }

    @FunctionalInterface
    public interface BatchMutation {
        GymData apply(GymData current) throws GymException, IOException;
    }

    public synchronized void applyBatch(java.util.function.Function<GymData, GymData> mutation)
            throws GymException, IOException {
        applyBatchChecked(mutation::apply);
    }

    public synchronized void applyBatchChecked(BatchMutation mutation)
            throws GymException, IOException {
        accessGuard.requireAccess(AccessScope.OWNER);
        GymData next = mutation.apply(data);
        if (next == null) throw new GymException("Import produced no updated workspace data.");
        store.save(next);
        data = next;
    }

    public static String nextReceiptNumber(List<Payment> existing, WorkspaceSettings settings, LocalDate paidOn) {
        return nextReceiptNumber(existing, java.util.Map.of(), settings, paidOn);
    }

    public static String nextReceiptNumber(List<Payment> existing, java.util.Map<String, Integer> highWaterMarks,
                                           WorkspaceSettings settings, LocalDate paidOn) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(false) : settings;
        String prefixYear = effective.receiptPrefix() + "-" + paidOn.getYear();
        String prefix = prefixYear + "-";
        Pattern seqPattern = Pattern.compile("^" + Pattern.quote(prefix) + "(\\d+)$", Pattern.CASE_INSENSITIVE);
        int max = highWaterMarks == null ? 0
                : Math.max(0, highWaterMarks.getOrDefault(prefixYear.toUpperCase(java.util.Locale.ROOT), 0));
        java.util.Set<String> usedCodes = new java.util.HashSet<>();
        for (Payment payment : existing) {
            String code = payment.receiptNumber();
            if (!code.isBlank()) usedCodes.add(code.toLowerCase(java.util.Locale.ROOT));
            Matcher m = seqPattern.matcher(code);
            if (m.matches()) {
                try {
                    max = Math.max(max, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int nextSeq = max + 1;
        String candidate = String.format(java.util.Locale.ROOT, "%s%04d", prefix, nextSeq);
        while (usedCodes.contains(candidate.toLowerCase(java.util.Locale.ROOT))) {
            nextSeq++;
            candidate = String.format(java.util.Locale.ROOT, "%s%04d", prefix, nextSeq);
        }
        return candidate;
    }

    public synchronized void reset(GymData replacement) throws GymException, IOException {
        accessGuard.requireAccess(AccessScope.OWNER);
        store.reset(replacement);
        data = replacement;
    }

    public synchronized void reload() throws IOException {
        GymData loaded = store.load();
        if (loaded == null) throw new IOException("No stored workspace data is available to reload.");
        data = loaded;
    }

    private synchronized void change(Change change) throws GymException, IOException {
        change(AccessScope.FRONT_DESK, change);
    }

    private synchronized void change(AccessScope scope, Change change) throws GymException, IOException {
        accessGuard.requireAccess(scope);
        Draft draft = new Draft(data);
        change.apply(draft);
        GymData next = new GymData(draft.members, draft.trainers, draft.plans,
                draft.memberships, draft.payments, draft.activity);
        store.save(next);
        data = next;
    }

    private static Member member(Draft data, UUID id) throws GymException {
        return data.members.stream().filter(member -> member.id().equals(id)).findFirst()
                .orElseThrow(() -> new GymException("Choose an existing member."));
    }

    private static Trainer trainer(Draft data, UUID id) throws GymException {
        return data.trainers.stream().filter(trainer -> trainer.id().equals(id)).findFirst()
                .orElseThrow(() -> new GymException("Choose an existing trainer."));
    }

    private static Plan plan(Draft data, UUID id) throws GymException {
        return data.plans.stream().filter(plan -> plan.id().equals(id)).findFirst()
                .orElseThrow(() -> new GymException("Choose an existing plan."));
    }

    private static Membership membership(Draft data, UUID id) throws GymException {
        return data.memberships.stream().filter(term -> term.id().equals(id)).findFirst()
                .orElseThrow(() -> new GymException("Choose an existing membership."));
    }

    private static long assigned(Draft draft, UUID id) {
        return draft.members.stream().filter(member -> id.equals(member.trainerId())).count();
    }

    private static String required(String value, String label, int limit) throws GymException {
        String cleaned = value == null ? "" : value.strip().replaceAll("\\s+", " ");
        if (cleaned.isEmpty() || cleaned.length() > limit || cleaned.chars().anyMatch(Character::isISOControl)) {
            throw new GymException(label + " must be between 1 and " + limit + " characters.");
        }
        return cleaned;
    }

    private static String phone(String value) throws GymException {
        String cleaned = value == null ? "" : value.replaceAll("[()\\s-]", "");
        if (cleaned.startsWith("+91") && cleaned.length() == 13 && cleaned.substring(3).matches("[0-9]{10}")) {
            return cleaned.substring(3);
        }
        if (cleaned.matches("\\+[1-9][0-9]{6,14}")) {
            return cleaned;
        }
        if (cleaned.matches("[0-9]{10}")) {
            return cleaned;
        }
        throw new GymException("Enter a 10-digit phone number or an international number with +country code.");
    }

    private static BigDecimal money(BigDecimal value, String currencyCode) throws GymException {
        int decimals = Money.fractionDigits(currencyCode);
        if (value == null || value.signum() <= 0 || value.compareTo(new BigDecimal("1000000")) > 0) {
            throw new GymException("Enter a positive plan fee up to 1,000,000 " + currencyCode + ".");
        }
        try {
            return value.setScale(decimals, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new GymException(decimals == 0
                    ? currencyCode + " uses whole units with no decimal places."
                    : "Enter a fee with at most " + decimals + " decimal places.");
        }
    }

    @FunctionalInterface
    private interface Change {
        void apply(Draft draft) throws GymException, IOException;
    }

    private final class Draft {
        private final List<Member> members;
        private final List<Trainer> trainers;
        private final List<Plan> plans;
        private final List<Membership> memberships;
        private final List<Payment> payments;
        private final List<Activity> activity;

        private Draft(GymData original) {
            members = new ArrayList<>(original.members());
            trainers = new ArrayList<>(original.trainers());
            plans = new ArrayList<>(original.plans());
            memberships = new ArrayList<>(original.memberships());
            payments = new ArrayList<>(original.payments());
            activity = new ArrayList<>(original.activity());
        }

        private void log(Activity.Kind kind, String title, String detail, UUID recordId) {
            activity.addFirst(new Activity(today(), kind, title, detail, recordId));
            if (activity.size() > ACTIVITY_LIMIT) activity.removeLast();
        }
    }
}
