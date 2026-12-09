package in.ironline.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Formats {
    public static final Locale INDIA = Locale.forLanguageTag("en-IN");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", INDIA);
    public static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd MMM", INDIA);

    private Formats() {}

    public static String date(LocalDate date) {
        return date == null ? "—" : DATE.format(date);
    }

    public static String money(BigDecimal amount) {
        String[] number = amount.stripTrailingZeros().toPlainString().split("\\.");
        String whole = number[0];
        StringBuilder grouped = new StringBuilder(whole);
        for (int index = whole.length() - 3; index > 0; index -= 2) grouped.insert(index, ',');
        if (number.length > 1) grouped.append('.').append(number[1].length() == 1 ? number[1] + "0" : number[1]);
        return "₹" + grouped;
    }

    public static boolean matches(String query, String... values) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        return false;
    }
}
