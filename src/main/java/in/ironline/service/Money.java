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
        return parseFee(raw, currencyCode, Formats.locale());
    }

    public static BigDecimal parseFee(String raw, String currencyCode, Locale locale) throws GymException {
        String code = normalizeCurrency(currencyCode);
        int decimals = fractionDigits(code);
        String clean = raw == null ? "" : raw.replace('\u00A0', ' ').replace('\u202F', ' ').strip();
        if (clean.isEmpty()) throw new GymException("Enter a subscription fee.");
        if (!clean.matches("[0-9.,]+")) {
            throw new GymException(decimals == 0
                    ? "Enter a whole amount in " + code + " with no decimal places."
                    : "Enter a fee in " + code + " with up to " + decimals + " decimal digits, such as 1500.50.");
        }

        Locale effectiveLocale = locale == null ? Locale.ROOT : locale;
        char decimalSep = java.text.DecimalFormatSymbols.getInstance(effectiveLocale).getDecimalSeparator();
        String normalized = normalizeDecimalLiteral(clean, code, decimals, decimalSep);
        return validateFee(new BigDecimal(normalized), code);
    }

    private static String normalizeDecimalLiteral(String clean, String code, int decimals, char localeDecimalSep)
            throws GymException {
        int dots = countChar(clean, '.');
        int commas = countChar(clean, ',');
        if (dots == 0 && commas == 0) {
            if (!clean.matches("[0-9]{1,8}")) {
                throw new GymException("Enter a fee between 0 and 99,999,999.");
            }
            return clean;
        }
        if (dots > 0 && commas > 0) {
            int lastDot = clean.lastIndexOf('.');
            int lastComma = clean.lastIndexOf(',');
            if (lastDot > lastComma && localeDecimalSep != ',') {
                String intPart = clean.substring(0, lastDot);
                String fracPart = clean.substring(lastDot + 1);
                if (isCommaGrouping(intPart) && isFraction(fracPart, decimals)) {
                    return intPart.replace(",", "") + "." + fracPart;
                }
            } else if (lastComma > lastDot && localeDecimalSep == ',') {
                String intPart = clean.substring(0, lastComma);
                String fracPart = clean.substring(lastComma + 1);
                if (isDotGrouping(intPart) && isFraction(fracPart, decimals)) {
                    return intPart.replace(".", "") + "." + fracPart;
                }
            }
            throw new GymException("Ambiguous or invalid number format '" + clean + "' for " + code + ".");
        }
        if (commas > 0) {
            if (localeDecimalSep == ',' && commas == 1) {
                int idx = clean.indexOf(',');
                String intPart = clean.substring(0, idx);
                String fracPart = clean.substring(idx + 1);
                if (intPart.matches("[0-9]{1,8}") && isFraction(fracPart, decimals)) {
                    return intPart + "." + fracPart;
                }
            } else if (localeDecimalSep != ',' && isCommaGrouping(clean)) {
                return clean.replace(",", "");
            }
            throw new GymException(localeDecimalSep == ','
                    ? "Enter a valid fee in " + code + " with up to " + decimals + " decimal digits."
                    : "Use '.' for decimals in " + code + "; '" + clean + "' has an invalid comma.");
        }
        // Only dots present
        if (dots == 1) {
            int idx = clean.indexOf('.');
            String intPart = clean.substring(0, idx);
            String fracPart = clean.substring(idx + 1);
            if (intPart.matches("[0-9]{1,8}") && isFraction(fracPart, decimals)) {
                return clean;
            }
        } else if (localeDecimalSep == ',' && isDotGrouping(clean)) {
            return clean.replace(".", "");
        }
        throw new GymException(decimals == 0
                ? "Enter a whole amount in " + code + " with no decimal places."
                : "Enter a fee in " + code + " with up to " + decimals + " decimal digits.");
    }

    private static boolean isFraction(String value, int decimals) {
        return decimals > 0 && value.matches("[0-9]{1," + decimals + "}");
    }

    private static boolean isCommaGrouping(String value) {
        return value.matches("[0-9]{1,3}(,[0-9]{3})+")
                || value.matches("[0-9]{1,2}(,[0-9]{2})*,[0-9]{3}");
    }

    private static boolean isDotGrouping(String value) {
        return value.matches("[0-9]{1,3}(\\.[0-9]{3})+");
    }

    private static int countChar(String text, char target) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == target) count++;
        }
        return count;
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
