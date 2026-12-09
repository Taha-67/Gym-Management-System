package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record Membership(UUID id, UUID memberId, String memberName, UUID planId, String planName,
                         Plan.Term term, BigDecimal fee, LocalDate start, LocalDate end) implements Serializable {
    public static final int EXPIRY_WINDOW_DAYS = 7;

    public enum Status {
        ACTIVE("Active"), EXPIRING("Expiring"), EXPIRED("Expired"),
        UPCOMING("Upcoming"), NONE("No membership"), ARCHIVED("Archived");

        private final String label;

        Status(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public static LocalDate expiryFor(LocalDate start, Plan.Term term) {
        return start.plusMonths(term.months()).minusDays(1);
    }

    public Status status(LocalDate date) {
        if (date.isBefore(start)) return Status.UPCOMING;
        if (date.isAfter(end)) return Status.EXPIRED;
        if (!end.isAfter(date.plusDays(EXPIRY_WINDOW_DAYS))) return Status.EXPIRING;
        return Status.ACTIVE;
    }
}
