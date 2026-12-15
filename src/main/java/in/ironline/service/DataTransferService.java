package in.ironline.service;

import in.ironline.model.*;
import in.ironline.persistence.BackupEntry;
import in.ironline.persistence.FileGymStore;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;

/** Transactional CSV preview, validation, duplicate detection, and spreadsheet-safe exports. */
public final class DataTransferService {
    public enum EntityKind {
        MEMBERS("Members", "members.csv"),
        TRAINERS("Trainers", "trainers.csv"),
        PLANS("Plans", "plans.csv"),
        MEMBERSHIPS("Memberships", "memberships.csv"),
        PAYMENTS("Payments", "payments.csv");

        private final String label;
        private final String defaultFileName;

        EntityKind(String label, String defaultFileName) {
            this.label = label;
            this.defaultFileName = defaultFileName;
        }

        public String label() { return label; }
        public String defaultFileName() { return defaultFileName; }
        @Override public String toString() { return label; }
    }

    public enum Field {
        NAME("Name", true),
        PHONE("Phone", false),
        EMAIL("Email", false),
        JOINED_ON("Joined on", false),
        TRAINER("Trainer", false),
        SPECIALTY("Specialty", false),
        CAPACITY("Capacity", false),
        PLAN_NAME("Plan", false),
        TERM("Term", false),
        FEE("Fee", false),
        CURRENCY("Currency", false),
        OFFERED("Offered", false),
        MEMBER("Member", false),
        START_DATE("Start date", false),
        PAID_ON("Paid on", false),
        METHOD("Payment method", false),
        AMOUNT("Amount", false),
        RECEIPT_NUMBER("Receipt number", false);

        private final String label;
        private final boolean genericRequired;

        Field(String label, boolean genericRequired) {
            this.label = label;
            this.genericRequired = genericRequired;
        }

        public String label() { return label; }
        @Override public String toString() { return label; }
    }

    public enum RowStatus {
        READY("Ready"),
        DUPLICATE("Duplicate (skip)"),
        ERROR("Error");

        private final String label;
        RowStatus(String label) { this.label = label; }
        public String label() { return label; }
        @Override public String toString() { return label; }
    }

    public record FieldSpec(Field field, boolean required, String... aliases) {}

    public record PreviewRow(int rowNumber, RowStatus status, String summary, String message) {}

    public record ImportPreview(
            EntityKind kind,
            List<PreviewRow> rows,
            int readyCount,
            int duplicateCount,
            int errorCount,
            GymData stagedData,
            List<String> headerErrors,
            boolean sourceDemo,
            String sourceFingerprint
    ) {
        public ImportPreview(EntityKind kind, List<PreviewRow> rows, int readyCount, int duplicateCount,
                             int errorCount, GymData stagedData, List<String> headerErrors) {
            this(kind, rows, readyCount, duplicateCount, errorCount, stagedData, headerErrors, false, "");
        }

        public boolean canCommit(boolean skipInvalidRows) {
            if (!headerErrors.isEmpty() || readyCount == 0) return false;
            return skipInvalidRows || errorCount == 0;
        }
    }

    public record ImportOutcome(int importedCount, int skippedDuplicates, int skippedErrors, BackupEntry safetyBackup) {}

    private static final List<DateTimeFormatter> IMPORT_DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("MMM dd, uuuu", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT)
    );

    private DataTransferService() {}

    public static List<FieldSpec> fieldsFor(EntityKind kind) {
        return switch (kind) {
            case MEMBERS -> List.of(
                    new FieldSpec(Field.NAME, true, "name", "full name", "member name", "member"),
                    new FieldSpec(Field.PHONE, true, "phone", "mobile", "phone number", "contact"),
                    new FieldSpec(Field.EMAIL, false, "email", "e-mail", "email address"),
                    new FieldSpec(Field.JOINED_ON, false, "joined", "joined on", "join date", "joined date"),
                    new FieldSpec(Field.TRAINER, false, "trainer", "coach", "trainer id", "assigned trainer"));
            case TRAINERS -> List.of(
                    new FieldSpec(Field.NAME, true, "name", "full name", "trainer name", "trainer", "coach"),
                    new FieldSpec(Field.PHONE, true, "phone", "mobile", "phone number", "contact"),
                    new FieldSpec(Field.SPECIALTY, true, "specialty", "focus", "discipline"),
                    new FieldSpec(Field.CAPACITY, false, "capacity", "max members", "spots", "limit"));
            case PLANS -> List.of(
                    new FieldSpec(Field.PLAN_NAME, true, "plan", "plan name", "name", "title"),
                    new FieldSpec(Field.TERM, true, "term", "duration", "billing term", "cycle"),
                    new FieldSpec(Field.FEE, true, "fee", "price", "amount"),
                    new FieldSpec(Field.CURRENCY, false, "currency", "currency code"),
                    new FieldSpec(Field.OFFERED, false, "offered", "offer", "status", "active"));
            case MEMBERSHIPS -> List.of(
                    new FieldSpec(Field.MEMBER, true, "member", "member name", "member id", "phone", "member phone"),
                    new FieldSpec(Field.PLAN_NAME, true, "plan", "plan name"),
                    new FieldSpec(Field.TERM, false, "term", "duration"),
                    new FieldSpec(Field.START_DATE, true, "start", "start date", "begins", "from"));
            case PAYMENTS -> List.of(
                    new FieldSpec(Field.MEMBER, true, "member", "member name", "member id", "phone"),
                    new FieldSpec(Field.PLAN_NAME, false, "plan", "plan name"),
                    new FieldSpec(Field.PAID_ON, true, "paid on", "payment date", "date"),
                    new FieldSpec(Field.METHOD, true, "method", "payment method", "mode"),
                    new FieldSpec(Field.AMOUNT, false, "amount", "fee", "paid"),
                    new FieldSpec(Field.CURRENCY, false, "currency", "currency code"),
                    new FieldSpec(Field.RECEIPT_NUMBER, false, "receipt", "receipt number", "receipt no", "invoice"));
        };
    }

    public static Map<Field, Integer> suggestMapping(EntityKind kind, List<String> headers) {
        Map<Field, Integer> mapping = new EnumMap<>(Field.class);
        List<FieldSpec> specs = fieldsFor(kind);
        Set<Integer> usedCols = new HashSet<>();
        for (FieldSpec spec : specs) {
            int matched = findBestColumn(headers, spec.aliases(), usedCols);
            if (matched >= 0) {
                mapping.put(spec.field(), matched);
                usedCols.add(matched);
            }
        }
        return mapping;
    }

    public static ImportPreview preview(EntityKind kind, CsvCodec.CsvTable table, Map<Field, Integer> mapping,
                                        GymData current, WorkspaceSettings settings, LocalDate today) {
        return preview(kind, table, mapping, current, settings, today, false, Map.of());
    }

    public static ImportPreview preview(EntityKind kind, CsvCodec.CsvTable table, Map<Field, Integer> mapping,
                                        GymData current, WorkspaceSettings settings, LocalDate today,
                                        boolean sourceDemo, Map<String, Integer> receiptHighWaterMarks) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(sourceDemo) : settings;
        String sourceFingerprint = FileGymStore.workspaceFingerprint(current, effective, sourceDemo);
        Map<String, Integer> highWater = receiptHighWaterMarks == null ? Map.of() : receiptHighWaterMarks;
        List<String> headerErrors = new ArrayList<>();
        for (FieldSpec spec : fieldsFor(kind)) {
            Integer idx = mapping.get(spec.field());
            if (spec.required() && (idx == null || idx < 0 || idx >= table.headers().size())) {
                headerErrors.add("Map required column: " + spec.field().label());
            }
        }
        if (!headerErrors.isEmpty()) {
            return new ImportPreview(kind, List.of(), 0, 0, 0, current, List.copyOf(headerErrors), sourceDemo, sourceFingerprint);
        }

        List<Member> members = new ArrayList<>(current.members());
        List<Trainer> trainers = new ArrayList<>(current.trainers());
        List<Plan> plans = new ArrayList<>(current.plans());
        List<Membership> memberships = new ArrayList<>(current.memberships());
        List<Payment> payments = new ArrayList<>(current.payments());
        List<Activity> activity = new ArrayList<>(current.activity());

        List<PreviewRow> previewRows = new ArrayList<>();
        int ready = 0;
        int duplicates = 0;
        int errors = 0;

        for (int r = 0; r < table.rows().size(); r++) {
            List<String> row = table.rows().get(r);
            int displayRow = r + 2; // 1-based including CSV header
            RowEval eval = switch (kind) {
                case MEMBERS -> evaluateMember(row, mapping, members, trainers, effective, today);
                case TRAINERS -> evaluateTrainer(row, mapping, trainers);
                case PLANS -> evaluatePlan(row, mapping, plans, effective);
                case MEMBERSHIPS -> evaluateMembership(row, mapping, members, plans, memberships, effective, today);
                case PAYMENTS -> evaluatePayment(row, mapping, members, memberships, payments, effective, today, highWater);
            };
            previewRows.add(new PreviewRow(displayRow, eval.status, eval.summary, eval.message));
            switch (eval.status) {
                case READY -> {
                    ready++;
                    eval.commit.run();
                }
                case DUPLICATE -> duplicates++;
                case ERROR -> errors++;
            }
        }

        if (ready > 0) {
            activity.addFirst(new Activity(today, switch (kind) {
                case MEMBERS -> Activity.Kind.MEMBER;
                case TRAINERS -> Activity.Kind.TRAINER;
                case PLANS, MEMBERSHIPS -> Activity.Kind.MEMBERSHIP;
                case PAYMENTS -> Activity.Kind.PAYMENT;
            }, "CSV import", ready + " " + kind.label().toLowerCase(Locale.ROOT) + " imported", null));
            while (activity.size() > 50) activity.removeLast();
        }

        GymData staged = ready == 0 ? current
                : new GymData(members, trainers, plans, memberships, payments, activity);
        return new ImportPreview(kind, List.copyOf(previewRows), ready, duplicates, errors, staged,
                List.of(), sourceDemo, sourceFingerprint);
    }

    public static ImportOutcome commitImport(FileGymStore store, GymService service,
                                             ImportPreview preview, boolean skipErrorRows) throws GymException, IOException {
        if (!preview.headerErrors().isEmpty()) {
            throw new GymException(String.join(" ", preview.headerErrors()));
        }
        if (!skipErrorRows && preview.errorCount() > 0) {
            throw new GymException("Fix " + preview.errorCount() + " invalid row(s) in the CSV or enable skipping invalid rows.");
        }
        if (preview.readyCount() == 0) {
            throw new GymException("No new valid rows were found to import.");
        }
        verifyPreviewMatchesWorkspace(store, service.data(), service.settings(), preview);
        BackupEntry safety = store.createBackup(BackupEntry.Kind.SAFETY);
        service.applyBatchChecked(current -> {
            verifyPreviewMatchesWorkspace(store, current, service.settings(), preview);
            return preview.stagedData();
        });
        return new ImportOutcome(preview.readyCount(), preview.duplicateCount(),
                skipErrorRows ? preview.errorCount() : 0, safety);
    }

    private static void verifyPreviewMatchesWorkspace(FileGymStore store, GymData currentData,
                                                    WorkspaceSettings currentSettings, ImportPreview preview) throws GymException {
        if (store.isDemo() != preview.sourceDemo()) {
            throw new GymException("Workspace switched since this CSV preview was prepared. Refresh the preview before importing.");
        }
        if (preview.sourceFingerprint() != null && !preview.sourceFingerprint().isBlank()) {
            String currentFingerprint = FileGymStore.workspaceFingerprint(currentData, currentSettings, store.isDemo());
            if (!Objects.equals(currentFingerprint, preview.sourceFingerprint())) {
                throw new GymException("Workspace data or settings changed since this CSV preview was prepared. Refresh the preview before importing.");
            }
        }
    }

    public static String exportCsv(EntityKind kind, GymData data, WorkspaceSettings settings, LocalDate today) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(false) : settings;
        GymOverview overview = new GymOverview(data, today);
        return switch (kind) {
            case MEMBERS -> {
                List<String> headers = List.of("Member ID", "Name", "Phone", "Email", "Joined On", "Trainer", "Status");
                List<List<String>> rows = data.members().stream().map(m -> List.of(
                        m.shortCode(), m.name(), m.phone(), m.email(),
                        Formats.date(m.joinedOn(), effective),
                        overview.trainerName(m), overview.status(m).toString())).toList();
                yield CsvCodec.write(headers, rows, true);
            }
            case TRAINERS -> {
                List<String> headers = List.of("Trainer ID", "Name", "Phone", "Specialty", "Assigned", "Capacity");
                List<List<String>> rows = data.trainers().stream().map(t -> List.of(
                        t.shortCode(), t.name(), t.phone(), t.specialty(),
                        Integer.toString(overview.roster(t.id()).size()),
                        Integer.toString(t.capacity()))).toList();
                yield CsvCodec.write(headers, rows, true);
            }
            case PLANS -> {
                List<String> headers = List.of("Plan Name", "Term", "Currency", "Fee", "Offered");
                List<List<String>> rows = data.plans().stream().map(p -> List.of(
                        p.name(), p.term().toString(), p.currencyCode(),
                        p.fee().toPlainString(), p.offered() ? "Yes" : "Retired")).toList();
                yield CsvCodec.write(headers, rows, true);
            }
            case MEMBERSHIPS -> {
                List<String> headers = List.of("Member", "Member ID", "Plan", "Term", "Start Date", "Expiry Date", "Currency", "Fee", "Status", "Payment");
                List<List<String>> rows = data.memberships().stream().map(s -> {
                    Member member = overview.member(s.memberId());
                    return List.of(
                            overview.memberName(s),
                            member == null ? "MBR-" + s.memberId().toString().substring(0, 8).toUpperCase(Locale.ROOT) : member.shortCode(),
                            s.planName(), s.term().toString(),
                            Formats.date(s.start(), effective),
                            Formats.date(s.end(), effective),
                            s.currencyCode(), s.fee().toPlainString(),
                            overview.status(s).toString(),
                            overview.paymentStatus(s));
                }).toList();
                yield CsvCodec.write(headers, rows, true);
            }
            case PAYMENTS -> {
                List<String> headers = List.of("Receipt Number", "Paid On", "Member", "Plan", "Method", "Currency", "Amount");
                List<List<String>> rows = data.payments().stream().map(p -> List.of(
                        p.receiptNumber(), Formats.date(p.paidOn(), effective),
                        p.memberName(), p.planName(), p.method().toString(),
                        p.currencyCode(), p.amount().toPlainString())).toList();
                yield CsvCodec.write(headers, rows, true);
            }
        };
    }

    public static List<Path> exportAllCsv(Path directory, GymData data, WorkspaceSettings settings, LocalDate today)
            throws IOException {
        List<Path> written = new ArrayList<>();
        for (EntityKind kind : EntityKind.values()) {
            Path target = directory.resolve(kind.defaultFileName());
            Reports.write(target, exportCsv(kind, data, settings, today));
            written.add(target);
        }
        return written;
    }

    private static RowEval evaluateMember(List<String> row, Map<Field, Integer> mapping, List<Member> members,
                                          List<Trainer> trainers, WorkspaceSettings settings, LocalDate today) {
        try {
            String name = cleanText(cell(row, mapping.get(Field.NAME)), "Name", 60);
            String phone = normalizePhone(cell(row, mapping.get(Field.PHONE)));
            String email = cell(row, mapping.get(Field.EMAIL)).strip();
            if (!email.isEmpty() && (email.length() > 90 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) {
                return RowEval.error(name, "Invalid email address: " + email);
            }
            if (members.stream().anyMatch(m -> m.phone().equals(phone))) {
                return RowEval.duplicate(name + " · " + phone, "Phone already exists in workspace or batch.");
            }
            String joinedRaw = cell(row, mapping.get(Field.JOINED_ON));
            LocalDate joined = joinedRaw.isBlank() ? today : parseDate(joinedRaw, settings);
            if (joined.isAfter(today.plusYears(1))) {
                return RowEval.error(name, "Join date cannot be more than one year in the future.");
            }
            String trainerRaw = cell(row, mapping.get(Field.TRAINER)).strip();
            UUID trainerId = null;
            if (!trainerRaw.isEmpty() && !"unassigned".equalsIgnoreCase(trainerRaw)) {
                Trainer match = trainers.stream()
                        .filter(t -> t.shortCode().equalsIgnoreCase(trainerRaw) || t.name().equalsIgnoreCase(trainerRaw))
                        .findFirst().orElse(null);
                if (match == null) {
                    return RowEval.error(name, "Trainer not found: " + trainerRaw);
                }
                long assignedCount = members.stream().filter(m -> match.id().equals(m.trainerId())).count();
                if (assignedCount >= match.capacity()) {
                    return RowEval.error(name, "Trainer " + match.name() + " has no remaining capacity.");
                }
                trainerId = match.id();
            }
            Member created = new Member(name, phone, email, joined).withTrainer(trainerId);
            return RowEval.ready(name + " · " + phone, "Ready to register", () -> members.add(created));
        } catch (GymException invalid) {
            return RowEval.error(cell(row, mapping.get(Field.NAME)), invalid.getMessage());
        }
    }

    private static RowEval evaluateTrainer(List<String> row, Map<Field, Integer> mapping, List<Trainer> trainers) {
        try {
            String name = cleanText(cell(row, mapping.get(Field.NAME)), "Name", 60);
            String phone = normalizePhone(cell(row, mapping.get(Field.PHONE)));
            String specialty = cleanText(cell(row, mapping.get(Field.SPECIALTY)), "Specialty", 45);
            String capRaw = cell(row, mapping.get(Field.CAPACITY)).strip();
            int capacity = capRaw.isEmpty() ? 5 : Integer.parseInt(capRaw);
            if (capacity < 1 || capacity > 100) {
                return RowEval.error(name, "Capacity must be between 1 and 100.");
            }
            if (trainers.stream().anyMatch(t -> t.phone().equals(phone))) {
                return RowEval.duplicate(name + " · " + phone, "Phone already belongs to a trainer.");
            }
            Trainer created = new Trainer(name, phone, specialty, capacity);
            return RowEval.ready(name + " · " + specialty, "Ready to add (" + capacity + " spots)",
                    () -> trainers.add(created));
        } catch (NumberFormatException invalidCap) {
            return RowEval.error(cell(row, mapping.get(Field.NAME)), "Capacity must be a whole number.");
        } catch (GymException invalid) {
            return RowEval.error(cell(row, mapping.get(Field.NAME)), invalid.getMessage());
        }
    }

    private static RowEval evaluatePlan(List<String> row, Map<Field, Integer> mapping,
                                        List<Plan> plans, WorkspaceSettings settings) {
        try {
            String planName = cleanText(cell(row, mapping.get(Field.PLAN_NAME)), "Plan name", 40);
            Plan.Term term = parseTerm(cell(row, mapping.get(Field.TERM)));
            String curRaw = cell(row, mapping.get(Field.CURRENCY)).strip();
            String currency = curRaw.isEmpty() ? settings.currencyCode() : Money.normalizeCurrency(curRaw);
            BigDecimal fee = Money.parseFee(cell(row, mapping.get(Field.FEE)), currency, settings.locale());
            if (fee.signum() <= 0 || fee.compareTo(new BigDecimal("1000000")) > 0) {
                return RowEval.error(planName, "Plan fee must be between 0 and 1,000,000 " + currency + ".");
            }
            String offeredRaw = cell(row, mapping.get(Field.OFFERED)).strip().toLowerCase(Locale.ROOT);
            boolean offered = offeredRaw.isEmpty() || !List.of("false", "no", "0", "retired", "inactive").contains(offeredRaw);
            if (plans.stream().anyMatch(p -> p.name().equalsIgnoreCase(planName) && p.term() == term)) {
                return RowEval.duplicate(planName + " · " + term, "Plan with matching name and term already exists.");
            }
            Plan created = new Plan(UUID.randomUUID(), planName, term, fee, offered, currency);
            return RowEval.ready(planName + " · " + term,
                    Formats.money(fee, currency, settings), () -> plans.add(created));
        } catch (IllegalArgumentException | GymException invalid) {
            return RowEval.error(cell(row, mapping.get(Field.PLAN_NAME)), invalid.getMessage());
        }
    }

    private static RowEval evaluateMembership(List<String> row, Map<Field, Integer> mapping,
                                              List<Member> members, List<Plan> plans,
                                              List<Membership> memberships, WorkspaceSettings settings, LocalDate today) {
        try {
            String memberKey = cell(row, mapping.get(Field.MEMBER)).strip();
            Member member = resolveMember(memberKey, members);
            String planKey = cell(row, mapping.get(Field.PLAN_NAME)).strip();
            String termKey = cell(row, mapping.get(Field.TERM)).strip();
            Plan plan = resolvePlan(planKey, termKey, plans);
            LocalDate start = parseDate(cell(row, mapping.get(Field.START_DATE)), settings);
            if (start.isBefore(member.joinedOn()) || start.isAfter(today.plusYears(10))) {
                return RowEval.error(member.name(), "Start date must fall between join date and 10 years ahead.");
            }
            LocalDate end = Membership.expiryFor(start, plan.term());
            if (memberships.stream().anyMatch(m -> m.memberId().equals(member.id())
                    && m.planId().equals(plan.id()) && m.start().equals(start))) {
                return RowEval.duplicate(member.name() + " · " + plan.name(),
                        "Matching subscription already exists.");
            }
            boolean overlaps = memberships.stream().anyMatch(m -> m.memberId().equals(member.id())
                    && !m.accessEnd().isBefore(m.start()) && !m.accessEnd().isBefore(start) && !m.start().isAfter(end));
            if (overlaps) {
                return RowEval.error(member.name() + " · " + plan.name(),
                        "Subscription dates overlap an existing term.");
            }
            Membership created = new Membership(UUID.randomUUID(), member.id(), member.name(),
                    plan.id(), plan.name(), plan.term(), plan.fee(), start, end, plan.currencyCode());
            return RowEval.ready(member.name() + " · " + plan.name(),
                    Formats.date(start, settings) + " – " + Formats.date(end, settings),
                    () -> memberships.add(created));
        } catch (GymException invalid) {
            return RowEval.error(cell(row, mapping.get(Field.MEMBER)), invalid.getMessage());
        }
    }

    private static RowEval evaluatePayment(List<String> row, Map<Field, Integer> mapping,
                                           List<Member> members, List<Membership> memberships,
                                           List<Payment> payments, WorkspaceSettings settings, LocalDate today,
                                           Map<String, Integer> highWaterMarks) {
        try {
            String memberKey = cell(row, mapping.get(Field.MEMBER)).strip();
            Member member = resolveMember(memberKey, members);
            String planFilter = cell(row, mapping.get(Field.PLAN_NAME)).strip();
            LocalDate paidOn = parseDate(cell(row, mapping.get(Field.PAID_ON)), settings);
            if (paidOn.isAfter(today) || paidOn.isBefore(member.joinedOn())) {
                return RowEval.error(member.name(), "Payment date must fall between join date and today.");
            }
            Payment.Method method = parseMethod(cell(row, mapping.get(Field.METHOD)));
            String customReceipt = cell(row, mapping.get(Field.RECEIPT_NUMBER)).strip();
            if (!customReceipt.isEmpty() && payments.stream().anyMatch(p -> p.receiptNumber().equalsIgnoreCase(customReceipt))) {
                return RowEval.duplicate(member.name() + " · " + customReceipt, "Receipt number already exists.");
            }

            List<Membership> memberTerms = memberships.stream()
                    .filter(s -> s.memberId().equals(member.id()))
                    .filter(s -> planFilter.isEmpty() || s.planName().equalsIgnoreCase(planFilter))
                    .toList();
            if (memberTerms.isEmpty()) {
                return RowEval.error(member.name(), "No matching subscription exists for this member.");
            }
            Map<UUID, BigDecimal> collected = new HashMap<>();
            for (Payment payment : payments) {
                collected.merge(payment.membershipId(), payment.amount(), BigDecimal::add);
            }
            List<Membership> unpaid = memberTerms.stream()
                    .filter(term -> term.fee().compareTo(collected.getOrDefault(term.id(), BigDecimal.ZERO)) > 0)
                    .toList();
            if (unpaid.isEmpty()) {
                return RowEval.duplicate(member.name() + " · " + memberTerms.getFirst().planName(),
                        "Matched subscription has no balance due.");
            }
            if (unpaid.size() > 1) {
                return RowEval.error(member.name(), "Multiple subscriptions have a balance due; specify a plan or record payment from the subscription.");
            }
            Membership target = unpaid.getFirst();
            BigDecimal previous = collected.getOrDefault(target.id(), BigDecimal.ZERO);
            BigDecimal balance = target.fee().subtract(previous);

            String curRaw = cell(row, mapping.get(Field.CURRENCY)).strip();
            if (!curRaw.isEmpty() && !Money.normalizeCurrency(curRaw).equals(target.currencyCode())) {
                return RowEval.error(member.name(), "Currency mismatch: subscription uses " + target.currencyCode());
            }
            String amtRaw = cell(row, mapping.get(Field.AMOUNT)).strip();
            if (amtRaw.isEmpty() && previous.signum() > 0) {
                return RowEval.error(member.name(), "Map the Amount column to settle a part-paid subscription.");
            }
            if (!amtRaw.isEmpty()) {
                BigDecimal amt = Money.parseFee(amtRaw, target.currencyCode(), settings.locale());
                if (amt.compareTo(balance) != 0) {
                    return RowEval.error(member.name(), "Amount mismatch: expected " + Formats.money(balance, target.currencyCode(), settings));
                }
            }
            String receiptCode = customReceipt.isEmpty()
                    ? GymService.nextReceiptNumber(payments, highWaterMarks, settings, paidOn)
                    : customReceipt;
            ReceiptSnapshot snapshot = ReceiptSnapshot.capture(settings, member, target);
            Payment created = new Payment(UUID.randomUUID(), target.id(), member.name(),
                    target.planName(), balance, paidOn, method, target.currencyCode(), receiptCode, snapshot);
            return RowEval.ready(member.name() + " · " + receiptCode,
                    Formats.money(created.amount(), created.currencyCode(), settings) + " (" + method + ")",
                    () -> payments.add(created));
        } catch (IllegalArgumentException | GymException invalid) {
            return RowEval.error(cell(row, mapping.get(Field.MEMBER)), invalid.getMessage());
        }
    }

    private static Member resolveMember(String key, List<Member> members) throws GymException {
        if (key.isEmpty()) throw new GymException("Member identifier is required.");
        String maybePhone = tryNormalizePhone(key);
        List<Member> matches = members.stream().filter(m ->
                m.shortCode().equalsIgnoreCase(key)
                        || (maybePhone != null && m.phone().equals(maybePhone))
                        || m.name().equalsIgnoreCase(key)).toList();
        if (matches.isEmpty()) throw new GymException("Member not found: " + key);
        if (matches.size() > 1) throw new GymException("Multiple members match '" + key + "'; use phone or Member ID.");
        return matches.getFirst();
    }

    private static Plan resolvePlan(String name, String termRaw, List<Plan> plans) throws GymException {
        if (name.isEmpty()) throw new GymException("Plan name is required.");
        Plan.Term term = termRaw.isEmpty() ? null : parseTerm(termRaw);
        List<Plan> matches = plans.stream()
                .filter(p -> p.name().equalsIgnoreCase(name))
                .filter(p -> term == null || p.term() == term)
                .toList();
        if (matches.isEmpty()) throw new GymException("Plan not found: " + name + (term == null ? "" : " (" + term + ")"));
        if (matches.size() > 1) throw new GymException("Multiple terms exist for '" + name + "'; map Term column.");
        if (!matches.getFirst().offered()) throw new GymException("Plan '" + name + "' is currently retired.");
        return matches.getFirst();
    }

    private static Plan.Term parseTerm(String raw) throws GymException {
        String clean = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        for (Plan.Term t : Plan.Term.values()) {
            if (t.name().equals(clean) || t.toString().equalsIgnoreCase(clean)) return t;
        }
        throw new GymException("Invalid term '" + raw + "' (expected Monthly, Quarterly, or Annual).");
    }

    private static Payment.Method parseMethod(String raw) throws GymException {
        String clean = raw == null ? "" : raw.strip();
        for (Payment.Method m : Payment.Method.values()) {
            if (m.name().equalsIgnoreCase(clean) || m.toString().equalsIgnoreCase(clean)) return m;
        }
        throw new GymException("Invalid payment method '" + raw + "'.");
    }

    private static LocalDate parseDate(String raw, WorkspaceSettings settings) throws GymException {
        String clean = raw == null ? "" : raw.strip();
        if (clean.isEmpty()) throw new GymException("Date value is missing.");
        try {
            return Formats.parseUserDate(clean, settings);
        } catch (DateTimeParseException ignored) {
        }
        for (DateTimeFormatter fmt : IMPORT_DATE_FORMATS) {
            try {
                return LocalDate.parse(clean, fmt);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new GymException("Unrecognized date format: '" + clean + "' (use YYYY-MM-DD or workspace format).");
    }

    private static String cleanText(String raw, String label, int limit) throws GymException {
        String cleaned = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
        if (cleaned.isEmpty() || cleaned.length() > limit || cleaned.chars().anyMatch(Character::isISOControl)) {
            throw new GymException(label + " must be 1–" + limit + " valid characters.");
        }
        return cleaned;
    }

    private static String normalizePhone(String value) throws GymException {
        String result = tryNormalizePhone(value);
        if (result == null) {
            throw new GymException("Invalid phone number (expected 10 digits or +country code).");
        }
        return result;
    }

    private static String tryNormalizePhone(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[()\\s-]", "");
        if (cleaned.startsWith("+91") && cleaned.length() == 13 && cleaned.substring(3).matches("[0-9]{10}")) {
            return cleaned.substring(3);
        }
        if (cleaned.matches("\\+[1-9][0-9]{6,14}") || cleaned.matches("[0-9]{10}")) {
            return cleaned;
        }
        return null;
    }

    private static int findBestColumn(List<String> headers, String[] aliases, Set<Integer> usedCols) {
        for (String alias : aliases) {
            for (int i = 0; i < headers.size(); i++) {
                if (!usedCols.contains(i) && headers.get(i).equalsIgnoreCase(alias)) return i;
            }
        }
        for (String alias : aliases) {
            for (int i = 0; i < headers.size(); i++) {
                if (!usedCols.contains(i) && headers.get(i).toLowerCase(Locale.ROOT).contains(alias)) return i;
            }
        }
        return -1;
    }

    private static String cell(List<String> row, Integer index) {
        if (index == null || index < 0 || index >= row.size()) return "";
        return row.get(index) == null ? "" : row.get(index);
    }

    private record RowEval(RowStatus status, String summary, String message, Runnable commit) {
        static RowEval ready(String summary, String message, Runnable commit) {
            return new RowEval(RowStatus.READY, summary, message, commit);
        }

        static RowEval duplicate(String summary, String message) {
            return new RowEval(RowStatus.DUPLICATE, summary, message, () -> {});
        }

        static RowEval error(String summary, String message) {
            return new RowEval(RowStatus.ERROR, summary == null || summary.isBlank() ? "Row" : summary, message, () -> {});
        }
    }
}
