package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.UUID;

public record Plan(UUID id, String name, Term term, BigDecimal fee, boolean offered) implements Serializable {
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
}
