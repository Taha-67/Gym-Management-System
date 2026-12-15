package in.ironline.service;

import in.ironline.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class GymOverview {
    private final GymData data;
    private final LocalDate today;
    private final Map<UUID, Member> members;
    private final Map<UUID, Trainer> trainers;
    private final Map<UUID, List<Payment>> payments;
    private final Map<UUID, BigDecimal> collected;
    private final Map<UUID, List<Membership>> memberships;
    private final Map<UUID, List<Member>> rosters;
    private final Map<UUID, Membership> displayMemberships;
    private final EnumMap<Membership.Status, Long> statusCounts;

    public GymOverview(GymData data, LocalDate today) {
        this.data = data;
        this.today = today;
        members = new HashMap<>(data.members().size() * 2);
        for (Member member : data.members()) members.put(member.id(), member);
        trainers = new HashMap<>(data.trainers().size() * 2);
        for (Trainer trainer : data.trainers()) trainers.put(trainer.id(), trainer);
        payments = new HashMap<>(data.payments().size() * 2);
        collected = new HashMap<>();
        for (Payment payment : data.payments()) {
            payments.computeIfAbsent(payment.membershipId(), ignored -> new ArrayList<>()).add(payment);
            collected.merge(payment.membershipId(), payment.amount(), BigDecimal::add);
        }

        Map<UUID, List<Membership>> grouped = new HashMap<>();
        for (Membership term : data.memberships()) {
            grouped.computeIfAbsent(term.memberId(), ignored -> new ArrayList<>()).add(term);
        }
        Comparator<Membership> byStartDesc = Comparator.comparing(Membership::start).reversed();
        Map<UUID, List<Membership>> sortedTerms = new HashMap<>(grouped.size() * 2);
        for (var entry : grouped.entrySet()) {
            entry.getValue().sort(byStartDesc);
            sortedTerms.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.memberships = sortedTerms;

        Map<UUID, List<Member>> byTrainer = new HashMap<>();
        Map<UUID, Membership> displayed = new HashMap<>(data.members().size() * 2);
        EnumMap<Membership.Status, Long> counts = new EnumMap<>(Membership.Status.class);
        for (Membership.Status s : Membership.Status.values()) counts.put(s, 0L);

        for (Member member : data.members()) {
            if (member.trainerId() != null) {
                byTrainer.computeIfAbsent(member.trainerId(), ignored -> new ArrayList<>()).add(member);
            }
            Membership current = resolveDisplayMembership(sortedTerms.getOrDefault(member.id(), List.of()), today);
            if (current != null) displayed.put(member.id(), current);
            Membership.Status status = current == null ? Membership.Status.NONE : current.status(today);
            counts.put(status, counts.get(status) + 1L);
        }
        Comparator<Member> byNameAsc = Comparator.comparing(Member::name, String.CASE_INSENSITIVE_ORDER);
        Map<UUID, List<Member>> immutableRosters = new HashMap<>(byTrainer.size() * 2);
        for (var entry : byTrainer.entrySet()) {
            entry.getValue().sort(byNameAsc);
            immutableRosters.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.rosters = immutableRosters;
        this.displayMemberships = displayed;
        this.statusCounts = counts;
    }

    public Member member(UUID id) { return members.get(id); }
    public Trainer trainer(UUID id) { return trainers.get(id); }
    public List<Payment> payments(UUID membershipId) {
        return List.copyOf(payments.getOrDefault(membershipId, List.of()));
    }

    public Payment payment(UUID membershipId) {
        List<Payment> entries = payments.get(membershipId);
        return entries == null ? null : entries.getLast();
    }

    public BigDecimal balance(Membership term) {
        return term.fee().subtract(collected.getOrDefault(term.id(), BigDecimal.ZERO)).max(BigDecimal.ZERO);
    }

    public String paymentStatus(Membership term) {
        if (balance(term).signum() == 0) return "Paid";
        return collected.getOrDefault(term.id(), BigDecimal.ZERO).signum() == 0 ? "Unpaid" : "Part paid";
    }

    public String memberName(Membership membership) {
        Member current = member(membership.memberId());
        return current == null ? membership.memberName() + " (removed)" : current.name();
    }

    public String trainerName(Member member) {
        Trainer current = trainer(member.trainerId());
        return current == null ? "Unassigned" : current.name();
    }

    public List<Member> roster(UUID trainerId) {
        return rosters.getOrDefault(trainerId, List.of());
    }

    public List<Membership> terms(UUID memberId) {
        return memberships.getOrDefault(memberId, List.of());
    }

    public Membership displayMembership(UUID memberId) {
        return displayMemberships.get(memberId);
    }

    private static Membership resolveDisplayMembership(List<Membership> terms, LocalDate today) {
        for (Membership term : terms) {
            if (!today.isBefore(term.start()) && !today.isAfter(term.accessEnd())) return term;
        }
        Membership next = null;
        for (Membership term : terms) {
            if (term.start().isAfter(today) && !term.accessEnd().isBefore(term.start())) next = term;
        }
        return next == null ? (terms.isEmpty() ? null : terms.getFirst()) : next;
    }

    public Membership.Status status(Member member) {
        Membership membership = displayMembership(member.id());
        return membership == null ? Membership.Status.NONE : membership.status(today);
    }

    public Membership.Status status(Membership membership) {
        return member(membership.memberId()) == null ? Membership.Status.ARCHIVED : membership.status(today);
    }

    public long count(Membership.Status status) {
        return statusCounts.getOrDefault(status, 0L);
    }

    public List<Membership> expiring() {
        return displayMemberships.values().stream()
                .filter(term -> term.status(today) == Membership.Status.EXPIRING)
                .sorted(Comparator.comparing(Membership::end)).toList();
    }

    public BigDecimal revenue() { return total(data.payments()); }

    public Map<String, BigDecimal> revenueByCurrency() { return totalByCurrency(data.payments()); }

    public static BigDecimal total(List<Payment> records) {
        return records.stream().map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal totalForCurrency(List<Payment> records, String currencyCode) {
        String code = Money.normalizeCurrency(currencyCode);
        return records.stream()
                .filter(p -> code.equals(p.currencyCode()))
                .map(Payment::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static Map<String, BigDecimal> totalByCurrency(List<Payment> records) {
        Map<String, BigDecimal> totals = new TreeMap<>();
        for (Payment payment : records) {
            totals.merge(payment.currencyCode(), payment.amount(), BigDecimal::add);
        }
        return Collections.unmodifiableMap(totals);
    }

    public Map<YearMonth, BigDecimal> monthlyRevenue(int months) {
        Map<YearMonth, BigDecimal> result = new LinkedHashMap<>();
        YearMonth current = YearMonth.from(today);
        for (int index = months - 1; index >= 0; index--) {
            result.put(current.minusMonths(index), BigDecimal.ZERO);
        }
        for (Payment payment : data.payments()) {
            result.computeIfPresent(YearMonth.from(payment.paidOn()),
                    (month, amount) -> amount.add(payment.amount()));
        }
        return result;
    }
}
