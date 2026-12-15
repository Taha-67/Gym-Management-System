package in.ironline.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Locale;
import java.util.UUID;

public record Payment(UUID id, UUID membershipId, String memberName, String planName,
                      BigDecimal amount, LocalDate paidOn, Method method,
                      String currencyCode, String receiptCode,
                      ReceiptSnapshot receiptSnapshot, Adjustment adjustment) implements Serializable {
    public enum Method {
        CASH("Cash"), UPI("UPI"), CARD("Card"), TRANSFER("Bank transfer");

        private final String label;

        Method(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public enum AdjustmentKind {
        REFUND("Refund"), CORRECTION("Correction");
        private final String label;
        AdjustmentKind(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public record Adjustment(UUID originalId, String originalReceipt, AdjustmentKind kind,
                             String reason, String recordedBy) implements Serializable {
        public Adjustment {
            java.util.Objects.requireNonNull(originalId);
            java.util.Objects.requireNonNull(kind);
            if (originalReceipt == null || originalReceipt.isBlank() || reason == null || reason.isBlank()
                    || recordedBy == null || recordedBy.isBlank()) {
                throw new IllegalArgumentException("An adjustment requires the original receipt, reason and owner.");
            }
        }
    }

    public Payment {
        currencyCode = normalizeCurrency(currencyCode);
        receiptCode = receiptCode == null ? "" : receiptCode.strip();
        if (adjustment != null && (amount.signum() >= 0 || receiptCode.isEmpty())) {
            throw new IllegalArgumentException("An adjustment requires a negative amount and its own receipt.");
        }
    }

    public Payment(UUID id, UUID membershipId, String memberName, String planName,
                   BigDecimal amount, LocalDate paidOn, Method method, String currencyCode,
                   String receiptCode, ReceiptSnapshot receiptSnapshot) {
        this(id, membershipId, memberName, planName, amount, paidOn, method, currencyCode,
                receiptCode, receiptSnapshot, null);
    }

    public String entryLabel() { return adjustment == null ? "Payment" : adjustment.kind().toString(); }

    /** Backwards-compatible v1.x constructor preserving INR currency and UUID-derived receipt fallback. */
    public Payment(UUID id, UUID membershipId, String memberName, String planName,
                   BigDecimal amount, LocalDate paidOn, Method method) {
        this(id, membershipId, memberName, planName, amount, paidOn, method, WorkspaceSettings.DEFAULT_CURRENCY, "", null);
    }

    /** Backwards-compatible v1.4.0-early constructor without immutable receipt snapshot (legacy behavior). */
    public Payment(UUID id, UUID membershipId, String memberName, String planName,
                   BigDecimal amount, LocalDate paidOn, Method method,
                   String currencyCode, String receiptCode) {
        this(id, membershipId, memberName, planName, amount, paidOn, method, currencyCode, receiptCode, null);
    }

    public Payment withReceiptSnapshot(ReceiptSnapshot snapshot) {
        return new Payment(id, membershipId, memberName, planName, amount, paidOn, method,
                currencyCode, receiptCode, snapshot, adjustment);
    }

    public String receiptNumber() {
        if (!receiptCode.isBlank()) return receiptCode;
        return "PAY-" + id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) return WorkspaceSettings.DEFAULT_CURRENCY;
        String clean = code.strip().toUpperCase(Locale.ROOT);
        Currency.getInstance(clean);
        return clean;
    }
}
