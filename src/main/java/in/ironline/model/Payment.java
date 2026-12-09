package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

public record Payment(UUID id, UUID membershipId, String memberName, String planName,
                      BigDecimal amount, LocalDate paidOn, Method method) implements Serializable {
    public enum Method {
        CASH("Cash"), UPI("UPI"), CARD("Card"), TRANSFER("Bank transfer");

        private final String label;

        Method(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public String receiptNumber() {
        return "PAY-" + id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }
}
