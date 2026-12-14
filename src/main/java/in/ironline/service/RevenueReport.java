package in.ironline.service;

import in.ironline.model.Payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record RevenueReport(Range range, List<Month> months, BigDecimal total, int paymentCount,
                            Map<String, BigDecimal> totalsByCurrency) {
    public RevenueReport(Range range, List<Month> months, BigDecimal total, int paymentCount) {
        this(range, months, total, paymentCount, computeTotals(months));
    }

    private static Map<String, BigDecimal> computeTotals(List<Month> months) {
        Map<String, BigDecimal> combined = new TreeMap<>();
        for (Month month : months) {
            month.totalsByCurrency().forEach((code, amount) -> combined.merge(code, amount, BigDecimal::add));
        }
        return java.util.Collections.unmodifiableMap(combined);
    }

    public record Range(YearMonth from, YearMonth through) {
        public boolean includes(LocalDate date) {
            YearMonth month = YearMonth.from(date);
            return (from == null || !month.isBefore(from)) && !month.isAfter(through);
        }

        public String label() {
            if (from == null) return "All history";
            return from.equals(through) ? Formats.monthYear(through)
                    : Formats.monthYear(from) + " – " + Formats.monthYear(through);
        }
    }

    public record Month(YearMonth month, List<Payment> payments, BigDecimal total,
                        Map<String, BigDecimal> totalsByCurrency) {
        public Month(YearMonth month, List<Payment> payments, BigDecimal total) {
            this(month, payments, total, GymOverview.totalByCurrency(payments));
        }

        public Range range() { return new Range(month, month); }
    }

    public static RevenueReport calculate(Range range, List<Payment> payments) {
        var buckets = new TreeMap<YearMonth, List<Payment>>();
        if (range.from() != null) {
            for (YearMonth month = range.from(); !month.isAfter(range.through()); month = month.plusMonths(1)) {
                buckets.put(month, new ArrayList<>());
            }
        }
        payments.stream().filter(payment -> range.includes(payment.paidOn()))
                .sorted(Comparator.comparing(Payment::paidOn).reversed().thenComparing(Payment::receiptNumber))
                .forEach(payment -> buckets.computeIfAbsent(YearMonth.from(payment.paidOn()), key -> new ArrayList<>())
                        .add(payment));
        List<Month> months = buckets.entrySet().stream().map(entry ->
                new Month(entry.getKey(), List.copyOf(entry.getValue()), GymOverview.total(entry.getValue()))).toList();
        BigDecimal total = months.stream().map(Month::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        int count = months.stream().mapToInt(month -> month.payments().size()).sum();
        return new RevenueReport(range, months, total, count);
    }
}
