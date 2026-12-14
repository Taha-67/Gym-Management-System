package in.ironline.service;

import in.ironline.model.GymException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Currency precision, validation, and symbol metadata helpers. */
public final class Money {
    public record CurrencyOption(String code, String label) {
        @Override public String toString() { return label; }
    }

    public static final List<CurrencyOption> PRESETS = List.of(
            new CurrencyOption("INR", "INR (₹) — Indian Rupee"),
            new CurrencyOption("USD", "USD ($) — US Dollar"),
            new CurrencyOption("EUR", "EUR (€) — Euro"),
            new CurrencyOption("GBP", "GBP (£) — British Pound"),
            new CurrencyOption("AED", "AED — UAE Dirham"),
            new CurrencyOption("AUD", "AUD (A$) — Australian Dollar"),
            new CurrencyOption("CAD", "CAD (CA$) — Canadian Dollar"),
            new CurrencyOption("SGD", "SGD (S$) — Singapore Dollar"),
            new CurrencyOption("JPY", "JPY (¥) — Japanese Yen"),
            new CurrencyOption("CHF", "CHF — Swiss Franc")
    );

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999");

    private Money() {}

    public static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) return "INR";
        String clean = code.strip().toUpperCase(Locale.ROOT);
        Currency.getInstance(clean);
        return clean;
    }

    public static int fractionDigits(String currencyCode) {
        Currency currency = Currency.getInstance(normalizeCurrency(currencyCode));
        return Math.max(0, currency.getDefaultFractionDigits());
    }

    public static BigDecimal validateFee(BigDecimal amount, String currencyCode) throws GymException {
        String code = normalizeCurrency(currencyCode);
        int decimals = fractionDigits(code);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new GymException("Enter a fee between 0 and 99,999,999.");
        }
        try {
            if (amount.stripTrailingZeros().scale() > decimals) {
                throw new GymException(decimals == 0
                        ? code + " uses whole currency units with no decimal places."
                        : "Enter an amount with up to " + decimals + " decimal digits.");
            }
            return amount.setScale(decimals, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException invalidScale) {
            throw new GymException("Enter an amount with up to " + decimals + " decimal digits.");
        }
    }

    public static BigDecimal parseFee(String raw, String currencyCode) throws GymException {
        String code = normalizeCurrency(currencyCode);
        int decimals = fractionDigits(code);
        String clean = raw == null ? "" : raw.strip().replace(",", "");
        if (clean.isEmpty()) throw new GymException("Enter a subscription fee.");
        String regex = decimals == 0 ? "[0-9]{1,8}" : "[0-9]{1,8}(\\.[0-9]{1," + decimals + "})?";
        if (!clean.matches(regex)) {
            throw new GymException(decimals == 0
                    ? "Enter a whole amount in " + code + " with no decimal places."
                    : "Enter a fee in " + code + " with up to " + decimals + " decimal digits, such as 1500.50.");
        }
        return validateFee(new BigDecimal(clean), code);
    }

    public static String symbol(String currencyCode, Locale locale) {
        String code = normalizeCurrency(currencyCode);
        return switch (code) {
            case "INR" -> "₹";
            case "USD" -> "$";
            case "EUR" -> "€";
            case "GBP" -> "£";
            case "JPY" -> "¥";
            case "AUD" -> "A$";
            case "CAD" -> "CA$";
            case "SGD" -> "S$";
            case "AED" -> "AED ";
            case "CHF" -> "CHF ";
            default -> Currency.getInstance(code).getSymbol(locale == null ? Locale.US : locale);
        };
    }

    public static List<Map.Entry<String, BigDecimal>> orderedEntries(Map<String, BigDecimal> totals, String primaryCurrency) {
        String primary = normalizeCurrency(primaryCurrency);
        return totals.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .sorted((a, b) -> {
                    if (a.getKey().equals(primary) && !b.getKey().equals(primary)) return -1;
                    if (!a.getKey().equals(primary) && b.getKey().equals(primary)) return 1;
                    return a.getKey().compareTo(b.getKey());
                })
                .toList();
    }
}
