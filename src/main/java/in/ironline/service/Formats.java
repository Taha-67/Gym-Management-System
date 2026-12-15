package in.ironline.service;

import in.ironline.model.WorkspaceSettings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Workspace-aware date, locale, and multi-currency formatting helpers. */
public final class Formats {
    public static final Locale INDIA = Locale.forLanguageTag("en-IN");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", INDIA);
    public static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd MMM", INDIA);

    private static volatile WorkspaceSettings active = WorkspaceSettings.defaults(true);

    private Formats() {}

    public static void configure(WorkspaceSettings settings) {
        active = settings == null ? WorkspaceSettings.defaults(true) : settings;
    }

    public static WorkspaceSettings activeSettings() {
        return active;
    }

    public static Locale locale() {
        return active.locale();
    }

    public static String currencyCode() {
        return active.currencyCode();
    }

    public static DateTimeFormatter dateFormatter() {
        return dateFormatter(active);
    }

    public static DateTimeFormatter dateFormatter(WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern(effective.dateFormat().fullPattern(), effective.locale());
    }

    public static DateTimeFormatter shortDateFormatter() {
        return shortDateFormatter(active);
    }

    public static DateTimeFormatter shortDateFormatter(WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern(effective.dateFormat().shortPattern(), effective.locale());
    }

    public static DateTimeFormatter compactDateFormatter(WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern(effective.dateFormat().compactPattern(), effective.locale());
    }

    public static String date(LocalDate date) {
        return date(date, active);
    }

    public static String date(LocalDate date, WorkspaceSettings settings) {
        return date == null ? "—" : dateFormatter(settings).format(date);
    }

    public static String shortDate(LocalDate date) {
        return shortDate(date, active);
    }

    public static String shortDate(LocalDate date, WorkspaceSettings settings) {
        return date == null ? "—" : shortDateFormatter(settings).format(date);
    }

    public static String compactDate(LocalDate date) {
        return compactDate(date, active);
    }

    public static String compactDate(LocalDate date, WorkspaceSettings settings) {
        return date == null ? "—" : compactDateFormatter(settings).format(date);
    }

    public static String heroDate(LocalDate date) {
        return heroDate(date, active);
    }

    public static String heroDate(LocalDate date, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        String pattern = "EEE, " + effective.dateFormat().fullPattern();
        return DateTimeFormatter.ofPattern(pattern, effective.locale()).format(date);
    }

    public static String monthYear(YearMonth month) {
        return monthYear(month, active);
    }

    public static String monthYear(YearMonth month, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern("MMM uuuu", effective.locale()).format(month);
    }

    public static String shortMonth(YearMonth month, boolean includeYear, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern(includeYear ? "MMM yy" : "MMM", effective.locale()).format(month);
    }

    public static String fullMonthYear(YearMonth month) {
        return fullMonthYear(month, active);
    }

    public static String fullMonthYear(YearMonth month, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        return DateTimeFormatter.ofPattern("MMMM uuuu", effective.locale()).format(month);
    }

    public static LocalDate parseUserDate(String text) {
        return parseUserDate(text, active);
    }

    public static LocalDate parseUserDate(String text, WorkspaceSettings settings) {
        if (text == null || text.isBlank()) return null;
        String clean = text.strip();
        WorkspaceSettings effective = settings == null ? active : settings;
        DateTimeFormatter primary = DateTimeFormatter.ofPattern(effective.dateFormat().fullPattern(), effective.locale())
                .withResolverStyle(ResolverStyle.STRICT);
        try {
            return LocalDate.parse(clean, primary);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDate.parse(clean, DATE.withResolverStyle(ResolverStyle.STRICT));
        } catch (DateTimeParseException ignored) {
        }
        return LocalDate.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE);
    }

    public static String money(BigDecimal amount) {
        return money(amount, active.currencyCode(), active);
    }

    public static String money(BigDecimal amount, String currencyCode) {
        return money(amount, currencyCode, active);
    }

    public static String money(BigDecimal amount, String currencyCode, WorkspaceSettings settings) {
        if (amount == null) return "—";
        WorkspaceSettings effective = settings == null ? active : settings;
        String code = Money.normalizeCurrency(currencyCode == null || currencyCode.isBlank()
                ? effective.currencyCode() : currencyCode);
        Locale targetLocale = effective.locale();
        int decimals = Money.fractionDigits(code);
        BigDecimal rounded = amount.setScale(decimals, RoundingMode.HALF_UP);
        boolean hasFraction = decimals > 0 && rounded.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0;

        if ("INR".equals(code) && ("IN".equalsIgnoreCase(targetLocale.getCountry()) || "hi".equalsIgnoreCase(targetLocale.getLanguage()))) {
            return formatIndianRupees(rounded, hasFraction);
        }

        NumberFormat nf = NumberFormat.getCurrencyInstance(targetLocale);
        nf.setCurrency(Currency.getInstance(code));
        nf.setMinimumFractionDigits(hasFraction ? decimals : 0);
        nf.setMaximumFractionDigits(decimals);
        if (nf instanceof DecimalFormat df) {
            DecimalFormatSymbols symbols = df.getDecimalFormatSymbols();
            symbols.setCurrencySymbol(Money.symbol(code, targetLocale));
            df.setDecimalFormatSymbols(symbols);
        }
        return nf.format(rounded);
    }

    public static String moneyTotals(Map<String, BigDecimal> totals, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        if (totals == null || totals.isEmpty()) {
            return money(BigDecimal.ZERO, effective.currencyCode(), effective);
        }
        List<Map.Entry<String, BigDecimal>> ordered = Money.orderedEntries(totals, effective.currencyCode());
        if (ordered.isEmpty()) {
            return money(BigDecimal.ZERO, effective.currencyCode(), effective);
        }
        return ordered.stream()
                .map(entry -> money(entry.getValue(), entry.getKey(), effective))
                .collect(Collectors.joining(" + "));
    }

    public static String compactMoney(double number) {
        return compactMoney(number, active.currencyCode(), active);
    }

    public static String compactMoney(double number, String currencyCode, WorkspaceSettings settings) {
        WorkspaceSettings effective = settings == null ? active : settings;
        String code = Money.normalizeCurrency(currencyCode);
        if (number < 0) return "−" + compactMoney(-number, code, effective);
        boolean indian = "INR".equals(code)
                && ("IN".equalsIgnoreCase(effective.locale().getCountry()) || "hi".equalsIgnoreCase(effective.locale().getLanguage()));
        if (indian) {
            if (number >= 100_000) return BigDecimal.valueOf(number / 100_000).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "L";
            if (number >= 1000) return BigDecimal.valueOf(number / 1000).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "k";
            return BigDecimal.valueOf(number).setScale(0, RoundingMode.HALF_UP).toPlainString();
        }
        if (number >= 1_000_000) return BigDecimal.valueOf(number / 1_000_000).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "M";
        if (number >= 1000) return BigDecimal.valueOf(number / 1000).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "k";
        return BigDecimal.valueOf(number).setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatIndianRupees(BigDecimal rounded, boolean hasFraction) {
        boolean negative = rounded.signum() < 0;
        BigDecimal abs = rounded.abs();
        String plain = hasFraction ? abs.toPlainString() : abs.setScale(0, RoundingMode.HALF_UP).toPlainString();
        String[] parts = plain.split("\\.");
        String whole = parts[0];
        StringBuilder grouped = new StringBuilder(whole);
        for (int index = whole.length() - 3; index > 0; index -= 2) grouped.insert(index, ',');
        if (parts.length > 1) {
            grouped.append('.').append(parts[1].length() == 1 ? parts[1] + "0" : parts[1]);
        }
        return (negative ? "-₹" : "₹") + grouped;
    }

    public static boolean matches(String query, String... values) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        return false;
    }
}
