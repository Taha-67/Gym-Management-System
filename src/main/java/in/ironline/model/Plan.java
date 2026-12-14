package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Locale;
import java.util.UUID;

public record Plan(UUID id, String name, Term term, BigDecimal fee, boolean offered, String currencyCode)
        implements Serializable {
    public enum Term {
        MONTHLY("Monthly", 1), QUARTERLY("Quarterly", 3), ANNUAL("Annual", 12);

        private final String label;
        private final int months;

        Term(String label, int months) {
            this.label = label;
            this.months = months;
        }

        public int months() { return months; }
        @Override public String toString() { return label; }
    }

    public Plan {
        currencyCode = normalizeCurrency(currencyCode);
    }

    /** Backwards-compatible v1.x constructor defaulting currency to INR. */
    public Plan(UUID id, String name, Term term, BigDecimal fee, boolean offered) {
        this(id, name, term, fee, offered, WorkspaceSettings.DEFAULT_CURRENCY);
    }

    private static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) return WorkspaceSettings.DEFAULT_CURRENCY;
        String clean = code.strip().toUpperCase(Locale.ROOT);
        Currency.getInstance(clean);
        return clean;
    }
}
