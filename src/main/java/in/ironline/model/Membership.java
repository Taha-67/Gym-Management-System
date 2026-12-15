package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public record Membership(UUID id, UUID memberId, String memberName, UUID planId, String planName,
                         Plan.Term term, BigDecimal fee, LocalDate start, LocalDate end,
                         String currencyCode, List<Hold> holds, LocalDate cancelledOn, BigDecimal discount) implements Serializable {
    public static final int EXPIRY_WINDOW_DAYS = 7;

    public enum Status {
        ACTIVE("Active"), EXPIRING("Expiring"), EXPIRED("Expired"),
        UPCOMING("Upcoming"), FROZEN("Frozen"), CANCELLED("Cancelled"), NONE("No membership"), ARCHIVED("Archived");

        private final String label;

        Status(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public record Hold(LocalDate from, LocalDate through) implements Serializable {
        public Hold {
            if (from == null || through == null || through.isBefore(from)) {
                throw new IllegalArgumentException("Invalid freeze dates.");
            }
        }

        public boolean includes(LocalDate date) {
            return !date.isBefore(from) && !date.isAfter(through);
        }
    }

    public Membership {
        currencyCode = normalizeCurrency(currencyCode);
        // Legacy serialization only admits ArrayList for collection fields.
        holds = holds == null ? new ArrayList<>() : new ArrayList<>(holds);
        discount = discount == null ? BigDecimal.ZERO : discount;
        if (discount.signum() < 0) throw new IllegalArgumentException("Discount must not be negative.");
        for (Hold hold : holds) {
            if (hold == null || hold.from().isBefore(start) || hold.through().isAfter(end)) {
                throw new IllegalArgumentException("Freeze dates must be inside the subscription term.");
            }
        }
        if (cancelledOn != null && cancelledOn.isAfter(end)) {
            throw new IllegalArgumentException("Cancellation date must be on or before expiry.");
        }
    }

    public Membership(UUID id, UUID memberId, String memberName, UUID planId, String planName,
                      Plan.Term term, BigDecimal fee, LocalDate start, LocalDate end, String currencyCode) {
        this(id, memberId, memberName, planId, planName, term, fee, start, end, currencyCode, List.of(), null, BigDecimal.ZERO);
    }

    @Override
    public List<Hold> holds() { return List.copyOf(holds); }

    public Membership withHold(Hold hold) {
        var updated = new ArrayList<>(holds);
        updated.add(hold);
        return new Membership(id, memberId, memberName, planId, planName, term, fee, start, end,
                currencyCode, updated, cancelledOn, discount);
    }

    public Membership cancelled(LocalDate date) {
        return new Membership(id, memberId, memberName, planId, planName, term, fee, start, end,
                currencyCode, holds, date, discount);
    }

    public LocalDate accessEnd() {
        return cancelledOn == null ? end : cancelledOn.minusDays(1);
    }

    /** Backwards-compatible v1.x constructor defaulting currency to INR. */
    public Membership(UUID id, UUID memberId, String memberName, UUID planId, String planName,
                      Plan.Term term, BigDecimal fee, LocalDate start, LocalDate end) {
        this(id, memberId, memberName, planId, planName, term, fee, start, end, WorkspaceSettings.DEFAULT_CURRENCY);
    }

    public static LocalDate expiryFor(LocalDate start, Plan.Term term) {
        return start.plusMonths(term.months()).minusDays(1);
    }

    public Status status(LocalDate date) {
        if (cancelledOn != null && !date.isBefore(cancelledOn)) return Status.CANCELLED;
        if (date.isBefore(start)) return Status.UPCOMING;
        if (date.isAfter(end)) return Status.EXPIRED;
        if (holds.stream().anyMatch(hold -> hold.includes(date))) return Status.FROZEN;
        if (!accessEnd().isAfter(date.plusDays(EXPIRY_WINDOW_DAYS))) return Status.EXPIRING;
        return Status.ACTIVE;
    }

    private static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) return WorkspaceSettings.DEFAULT_CURRENCY;
        String clean = code.strip().toUpperCase(Locale.ROOT);
        Currency.getInstance(clean);
        return clean;
    }
}
