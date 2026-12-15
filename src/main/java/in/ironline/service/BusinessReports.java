package in.ironline.service;

import in.ironline.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/** Date-filtered business reporting engine for revenue, plans, renewals, and tax-ready ledgers. */
public final class BusinessReports {
    public enum DateRangePreset {
        LAST_30_DAYS("Last 30 days"),
        THIS_MONTH("This month"),
        LAST_3_MONTHS("Last 3 months"),
        LAST_6_MONTHS("Last 6 months"),
        YEAR_TO_DATE("Year to date"),
        ALL_HISTORY("All history"),
        CUSTOM("Custom range");

        private final String label;
        DateRangePreset(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public enum ReportKind {
        REVENUE("Revenue & collections"),
        MEMBERSHIPS("Memberships & plans"),
        RENEWALS("Renewals & unpaid pipeline"),
        LEDGER("Payment & tax ledger");

        private final String title;
        ReportKind(String title) { this.title = title; }
        public String title() { return title; }
        @Override public String toString() { return title; }
    }

    public record DateRange(LocalDate from, LocalDate through, String label) {
        public static DateRange preset(DateRangePreset preset, LocalDate today, WorkspaceSettings settings) {
            return switch (preset) {
                case LAST_30_DAYS -> custom(today.minusDays(29), today, "Last 30 days", settings);
                case THIS_MONTH -> custom(today.withDayOfMonth(1), today, "This month", settings);
                case LAST_3_MONTHS -> custom(today.minusMonths(2).withDayOfMonth(1), today, "Last 3 months", settings);
                case LAST_6_MONTHS -> custom(today.minusMonths(5).withDayOfMonth(1), today, "Last 6 months", settings);
                case YEAR_TO_DATE -> custom(today.withDayOfYear(1), today, "Year to date", settings);
                case ALL_HISTORY -> new DateRange(null, today, "All history");
                case CUSTOM -> custom(today.minusDays(29), today, null, settings);
            };
        }

        public static DateRange custom(LocalDate from, LocalDate through, String overrideLabel, WorkspaceSettings settings) {
            if (through != null && from != null && through.isBefore(from)) {
                throw new IllegalArgumentException("End date cannot be earlier than start date.");
            }
            String text = overrideLabel != null ? overrideLabel
                    : (from == null ? "Through " + Formats.date(through, settings)
                    : Formats.date(from, settings) + " – " + Formats.date(through, settings));
            return new DateRange(from, through, text);
        }

        public boolean includes(LocalDate date) {
            if (date == null) return false;
            return (from == null || !date.isBefore(from)) && (through == null || !date.isAfter(through));
        }
    }

    public record MethodRow(Payment.Method method, int paymentCount, Map<String, BigDecimal> totalsByCurrency, double sharePercent) {}

    public record PlanRow(String planName, Plan.Term term, String currencyCode, BigDecimal listedFee, boolean offered,
                          long startsInRange, long activeSubscribers, long unpaidCount, Map<String, BigDecimal> collectedByCurrency) {}

    public record RenewalRow(String memberName, String memberPhone, String planName, LocalDate endDate,
                             Membership.Status status, String paymentStatus, String currencyCode,
                             BigDecimal fee, BigDecimal balance) {
        public boolean paid() { return "Paid".equals(paymentStatus); }
    }

    public record ReportSnapshot(
            DateRange range,
            LocalDate generatedOn,
            int totalMembers,
            long activeMembers,
            long expiringMembers,
            long expiredMembers,
            long upcomingMembers,
            int paymentCount,
            Map<String, BigDecimal> collectedByCurrency,
            Map<String, BigDecimal> averageTicketByCurrency,
            long unpaidSubscriptionsCount,
            Map<String, BigDecimal> unpaidByCurrency,
            List<MethodRow> methodBreakdown,
            List<PlanRow> planBreakdown,
            List<RenewalRow> renewalPipeline,
            List<Payment> ledgerPayments
    ) {}

    private BusinessReports() {}

    public static ReportSnapshot calculate(GymData data, WorkspaceSettings settings, DateRange range, LocalDate today) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(false) : settings;
        GymOverview overview = new GymOverview(data, today);

        List<Payment> filteredPayments = data.payments().stream()
                .filter(p -> range.includes(p.paidOn()))
                .sorted(Comparator.comparing(Payment::paidOn).reversed().thenComparing(Payment::receiptNumber))
                .toList();

        Map<String, BigDecimal> collected = GymOverview.totalByCurrency(filteredPayments);
        Map<String, Long> countByCurrency = new TreeMap<>();
        for (Payment p : filteredPayments) countByCurrency.merge(p.currencyCode(), 1L, Long::sum);
        Map<String, BigDecimal> averages = new TreeMap<>();
        collected.forEach((cur, sum) -> {
            long cnt = countByCurrency.getOrDefault(cur, 0L);
            if (cnt > 0) {
                int scale = Money.fractionDigits(cur);
                averages.put(cur, sum.divide(BigDecimal.valueOf(cnt), scale, RoundingMode.HALF_UP));
            }
        });

        List<MethodRow> methods = new ArrayList<>();
        int totalPayCount = filteredPayments.size();
        for (Payment.Method method : Payment.Method.values()) {
            List<Payment> slice = filteredPayments.stream().filter(p -> p.method() == method).toList();
            double share = totalPayCount == 0 ? 0.0 : (100.0 * slice.size() / totalPayCount);
            methods.add(new MethodRow(method, slice.size(), GymOverview.totalByCurrency(slice), share));
        }

        // Unpaid & renewal pipeline
        List<Membership> unpaidTerms = data.memberships().stream()
                .filter(s -> overview.balance(s).signum() > 0)
                .toList();
        Map<String, BigDecimal> unpaidTotals = new TreeMap<>();
        for (Membership s : unpaidTerms) unpaidTotals.merge(s.currencyCode(), overview.balance(s), BigDecimal::add);

        List<RenewalRow> renewals = new ArrayList<>();
        for (Membership term : data.memberships()) {
            Member member = overview.member(term.memberId());
            Membership.Status status = overview.status(term);
            BigDecimal balance = overview.balance(term);
            boolean current = member != null && term.equals(overview.displayMembership(member.id()));
            if (balance.signum() > 0 || (current && (status == Membership.Status.EXPIRING
                    || status == Membership.Status.EXPIRED || status == Membership.Status.FROZEN
                    || status == Membership.Status.CANCELLED))) {
                renewals.add(new RenewalRow(overview.memberName(term), member == null ? "" : member.phone(),
                        term.planName(), term.end(), status, overview.paymentStatus(term), term.currencyCode(),
                        term.fee(), balance));
            }
        }
        renewals.sort(Comparator.comparing(RenewalRow::endDate).thenComparing(RenewalRow::memberName));

        // Map payments in range back to memberships/plans for plan performance breakdown
        Map<UUID, Membership> membershipById = new HashMap<>();
        for (Membership s : data.memberships()) membershipById.put(s.id(), s);

        List<PlanRow> planRows = new ArrayList<>();
        for (Plan plan : data.plans().stream().sorted(Comparator.comparing(Plan::name, String.CASE_INSENSITIVE_ORDER)).toList()) {
            long starts = data.memberships().stream()
                    .filter(s -> s.planId().equals(plan.id()) && range.includes(s.start())).count();
            long activeSubs = data.members().stream()
                    .map(m -> overview.displayMembership(m.id()))
                    .filter(Objects::nonNull)
                    .filter(s -> s.planId().equals(plan.id())
                            && (s.status(today) == Membership.Status.ACTIVE || s.status(today) == Membership.Status.EXPIRING))
                    .count();
            long unpaid = data.memberships().stream()
                    .filter(s -> s.planId().equals(plan.id()) && overview.balance(s).signum() > 0)
                    .count();
            Map<String, BigDecimal> planCollected = new TreeMap<>();
            for (Payment p : filteredPayments) {
                Membership s = membershipById.get(p.membershipId());
                if (s != null && s.planId().equals(plan.id())) {
                    planCollected.merge(p.currencyCode(), p.amount(), BigDecimal::add);
                }
            }
            planRows.add(new PlanRow(plan.name(), plan.term(), plan.currencyCode(), plan.fee(), plan.offered(),
                    starts, activeSubs, unpaid, Collections.unmodifiableMap(planCollected)));
        }

        return new ReportSnapshot(
                range,
                today,
                data.members().size(),
                overview.count(Membership.Status.ACTIVE),
                overview.count(Membership.Status.EXPIRING),
                overview.count(Membership.Status.EXPIRED),
                overview.count(Membership.Status.UPCOMING),
                totalPayCount,
                Collections.unmodifiableMap(collected),
                Collections.unmodifiableMap(averages),
                unpaidTerms.size(),
                Collections.unmodifiableMap(unpaidTotals),
                List.copyOf(methods),
                List.copyOf(planRows),
                List.copyOf(renewals),
                filteredPayments
        );
    }

    public static String toCsv(ReportSnapshot snap, ReportKind kind, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(false) : settings;
        return switch (kind) {
            case REVENUE -> CsvCodec.write(
                    List.of("Payment Method", "Payments", "Count Share (%)", "Collected in Range"),
                    snap.methodBreakdown().stream().map(m -> List.of(
                            m.method().toString(),
                            Integer.toString(m.paymentCount()),
                            String.format(Locale.ROOT, "%.1f%%", m.sharePercent()),
                            Formats.moneyTotals(m.totalsByCurrency(), effective))).toList(),
                    true);
            case MEMBERSHIPS -> CsvCodec.write(
                    List.of("Plan", "Term", "Listed Fee", "Status", "Started in Range", "Active Now", "Unpaid Now", "Collected in Range"),
                    snap.planBreakdown().stream().map(p -> List.of(
                            p.planName(), p.term().toString(),
                            Formats.money(p.listedFee(), p.currencyCode(), effective),
                            p.offered() ? "Offered" : "Retired",
                            Long.toString(p.startsInRange()),
                            Long.toString(p.activeSubscribers()),
                            Long.toString(p.unpaidCount()),
                            p.collectedByCurrency().isEmpty()
                                    ? Formats.money(BigDecimal.ZERO, p.currencyCode(), effective)
                                    : Formats.moneyTotals(p.collectedByCurrency(), effective))).toList(),
                    true);
            case RENEWALS -> CsvCodec.write(
                    List.of("Member", "Phone", "Plan", "End Date", "Current Status", "Current Fee Status", "Currency", "Fee", "Balance Due"),
                    snap.renewalPipeline().stream().map(r -> List.of(
                            r.memberName(), r.memberPhone(), r.planName(),
                            Formats.date(r.endDate(), effective),
                            r.status().toString(), r.paymentStatus(),
                            r.currencyCode(), r.fee().toPlainString(), r.balance().toPlainString())).toList(),
                    true);
            case LEDGER -> CsvCodec.write(
                    List.of("Receipt", "Recorded On", "Member", "Plan", "Method", "Currency", "Amount",
                            "Entry", "Original Receipt", "Adjustment Reason", "Recorded By"),
                    snap.ledgerPayments().stream().map(p -> List.of(
                            p.receiptNumber(), Formats.date(p.paidOn(), effective),
                            p.memberName(), p.planName(), p.method().toString(),
                            p.currencyCode(), p.amount().toPlainString(), p.entryLabel(),
                            p.adjustment() == null ? "" : p.adjustment().originalReceipt(),
                            p.adjustment() == null ? "" : p.adjustment().reason(),
                            p.adjustment() == null ? "" : p.adjustment().recordedBy())).toList(),
                    true);
        };
    }
}
