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
    private final Map<UUID, Payment> payments;
    private final Map<UUID, List<Membership>> memberships;

    public GymOverview(GymData data, LocalDate today) {
        this.data = data;
        this.today = today;
        members = data.members().stream().collect(Collectors.toMap(Member::id, Function.identity()));
        trainers = data.trainers().stream().collect(Collectors.toMap(Trainer::id, Function.identity()));
        payments = data.payments().stream().collect(Collectors.toMap(Payment::membershipId, Function.identity()));
        memberships = data.memberships().stream().collect(Collectors.groupingBy(Membership::memberId));
    }

    public Member member(UUID id) { return members.get(id); }
    public Trainer trainer(UUID id) { return trainers.get(id); }
    public Payment payment(UUID membershipId) { return payments.get(membershipId); }

    public String memberName(Membership membership) {
        Member current = member(membership.memberId());
        return current == null ? membership.memberName() + " (removed)" : current.name();
    }

    public String trainerName(Member member) {
        Trainer current = trainer(member.trainerId());
        return current == null ? "Unassigned" : current.name();
    }

    public List<Member> roster(UUID trainerId) {
        return data.members().stream().filter(member -> trainerId.equals(member.trainerId()))
                .sorted(Comparator.comparing(Member::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public List<Membership> terms(UUID memberId) {
        return memberships.getOrDefault(memberId, List.of()).stream()
                .sorted(Comparator.comparing(Membership::start).reversed()).toList();
    }

    public Membership displayMembership(UUID memberId) {
        List<Membership> terms = terms(memberId);
        for (Membership term : terms) {
            if (!today.isBefore(term.start()) && !today.isAfter(term.end())) return term;
        }
        Membership next = null;
        for (Membership term : terms) {
            if (term.start().isAfter(today)) next = term;
        }
        return next == null ? terms.stream().findFirst().orElse(null) : next;
    }

    public Membership.Status status(Member member) {
        Membership membership = displayMembership(member.id());
        return membership == null ? Membership.Status.NONE : membership.status(today);
    }

    public Membership.Status status(Membership membership) {
        return member(membership.memberId()) == null ? Membership.Status.ARCHIVED : membership.status(today);
    }

    public long count(Membership.Status status) {
        return data.members().stream().filter(member -> status(member) == status).count();
    }

    public List<Membership> expiring() {
        return data.members().stream().map(member -> displayMembership(member.id()))
                .filter(Objects::nonNull).filter(term -> term.status(today) == Membership.Status.EXPIRING)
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
