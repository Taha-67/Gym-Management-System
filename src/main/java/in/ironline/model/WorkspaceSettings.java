package in.ironline.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/** Per-workspace business, regional i18n, and receipt branding configuration. */
public record WorkspaceSettings(
        String gymName,
        String branch,
        String location,
        LocalTime opens,
        LocalTime closes,
        Set<DayOfWeek> openDays,
        Payment.Method paymentMethod,
        boolean renewalBadge,
        String localeTag,
        String currencyCode,
        String timeZoneId,
        DateStyle dateFormat,
        String gymPhone,
        String gymEmail,
        String taxId,
        String receiptPrefix,
        String receiptFooter,
        GymLogo logo
) {
    public static final String DEFAULT_LOCALE = "en-IN";
    public static final String DEFAULT_CURRENCY = "INR";
    public static final String DEFAULT_TIME_ZONE = "Asia/Kolkata";
    public static final String DEFAULT_RECEIPT_PREFIX = "GS";
    public static final int MAX_LOGO_BYTES = 512 * 1024;

    public enum DateStyle {
        MEDIUM_DMY("dd MMM uuuu", "dd MMM", "dd MMM yy", "14 Dec 2026"),
        MEDIUM_MDY("MMM dd, uuuu", "MMM dd", "MMM d, yy", "Dec 14, 2026"),
        ISO_YMD("uuuu-MM-dd", "MM-dd", "uu-MM-dd", "2026-12-14"),
        SLASH_DMY("dd/MM/uuuu", "dd/MM", "dd/MM/yy", "14/12/2026"),
        SLASH_MDY("MM/dd/uuuu", "MM/dd", "MM/dd/yy", "12/14/2026");

        private final String fullPattern;
        private final String shortPattern;
        private final String compactPattern;
        private final String example;

        DateStyle(String fullPattern, String shortPattern, String compactPattern, String example) {
            this.fullPattern = fullPattern;
            this.shortPattern = shortPattern;
            this.compactPattern = compactPattern;
            this.example = example;
        }

        public String fullPattern() { return fullPattern; }
        public String shortPattern() { return shortPattern; }
        public String compactPattern() { return compactPattern; }
        public String example() { return example; }

        @Override
        public String toString() { return example + " (" + fullPattern.replace('u', 'y') + ")"; }
    }

    public static final class GymLogo {
        public static final GymLogo EMPTY = new GymLogo(new byte[0]);

        private final byte[] bytes;

        private GymLogo(byte[] bytes) {
            this.bytes = bytes.length == 0 ? new byte[0] : Arrays.copyOf(bytes, bytes.length);
        }

        public static GymLogo of(byte[] bytes) {
            if (bytes == null || bytes.length == 0) return EMPTY;
            if (bytes.length > MAX_LOGO_BYTES) {
                throw new IllegalArgumentException("Logo file must be 512 KB or smaller.");
            }
            return new GymLogo(bytes);
        }

        public byte[] bytes() {
            return bytes.length == 0 ? bytes : Arrays.copyOf(bytes, bytes.length);
        }

        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public boolean equals(Object other) {
            return this == other || (other instanceof GymLogo that && Arrays.equals(this.bytes, that.bytes));
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }
    }

    public WorkspaceSettings {
        gymName = gymName == null ? "" : gymName;
        branch = branch == null ? "" : branch;
        location = location == null ? "" : location;
        openDays = openDays == null ? Set.of() : Set.copyOf(openDays);
        if ((opens == null) != (closes == null) || (opens != null && !closes.isAfter(opens))) {
            throw new IllegalArgumentException("Opening and closing times must be on the same day, with closing after opening.");
        }
        localeTag = normalizeLocale(localeTag);
        currencyCode = normalizeCurrency(currencyCode);
        timeZoneId = normalizeZone(timeZoneId);
        dateFormat = dateFormat == null ? DateStyle.MEDIUM_DMY : dateFormat;
        gymPhone = gymPhone == null ? "" : gymPhone;
        gymEmail = gymEmail == null ? "" : gymEmail;
        taxId = taxId == null ? "" : taxId;
        receiptPrefix = normalizePrefix(receiptPrefix);
        receiptFooter = receiptFooter == null ? "" : receiptFooter;
        logo = logo == null ? GymLogo.EMPTY : logo;
    }

    /** Backwards-compatible v1.x constructor defaulting to Indian regional settings and default receipt branding. */
    public WorkspaceSettings(String gymName, String branch, String location, LocalTime opens, LocalTime closes,
                             Set<DayOfWeek> openDays, Payment.Method paymentMethod, boolean renewalBadge) {
        this(gymName, branch, location, opens, closes, openDays, paymentMethod, renewalBadge,
                DEFAULT_LOCALE, DEFAULT_CURRENCY, DEFAULT_TIME_ZONE, DateStyle.MEDIUM_DMY,
                "", "", "", DEFAULT_RECEIPT_PREFIX, "", GymLogo.EMPTY);
    }

    public static WorkspaceSettings defaults(boolean demo) {
        return demo ? new WorkspaceSettings(
                "GymStack Demo", "Central branch", "",
                LocalTime.of(6, 0), LocalTime.of(22, 0),
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), null, true,
                DEFAULT_LOCALE, DEFAULT_CURRENCY, DEFAULT_TIME_ZONE, DateStyle.MEDIUM_DMY,
                "", "", "", DEFAULT_RECEIPT_PREFIX,
                "Thank you for training with GymStack Demo.", GymLogo.EMPTY)
                : new WorkspaceSettings(
                "", "", "", null, null,
                EnumSet.allOf(DayOfWeek.class), null, true,
                DEFAULT_LOCALE, DEFAULT_CURRENCY, DEFAULT_TIME_ZONE, DateStyle.MEDIUM_DMY,
                "", "", "", DEFAULT_RECEIPT_PREFIX, "", GymLogo.EMPTY);
    }

    public WorkspaceSettings withRegional(String nextLocaleTag, String nextCurrencyCode,
                                          String nextTimeZoneId, DateStyle nextDateFormat) {
        return new WorkspaceSettings(gymName, branch, location, opens, closes, openDays, paymentMethod, renewalBadge,
                nextLocaleTag, nextCurrencyCode, nextTimeZoneId, nextDateFormat,
                gymPhone, gymEmail, taxId, receiptPrefix, receiptFooter, logo);
    }

    public WorkspaceSettings withReceiptProfile(String nextGymPhone, String nextGymEmail, String nextTaxId,
                                                String nextReceiptPrefix, String nextReceiptFooter, GymLogo nextLogo) {
        return new WorkspaceSettings(gymName, branch, location, opens, closes, openDays, paymentMethod, renewalBadge,
                localeTag, currencyCode, timeZoneId, dateFormat,
                nextGymPhone, nextGymEmail, nextTaxId, nextReceiptPrefix, nextReceiptFooter, nextLogo);
    }

    public Locale locale() {
        return Locale.forLanguageTag(localeTag);
    }

    public Currency currency() {
        return Currency.getInstance(currencyCode);
    }

    public ZoneId zoneId() {
        return ZoneId.of(timeZoneId);
    }

    public static WorkspaceSettings load(Path file, WorkspaceSettings defaults) throws IOException {
        Properties values = new Properties();
        try (var input = Files.newInputStream(file)) {
            values.load(input);
        } catch (NoSuchFileException missing) {
            return defaults;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Workspace settings could not be read.", invalid);
        }
        try {
            var days = EnumSet.noneOf(DayOfWeek.class);
            String savedDays = values.getProperty("openDays", "");
            if (!savedDays.isEmpty()) {
                for (String day : savedDays.split(",")) days.add(DayOfWeek.valueOf(day));
            }
            String method = values.getProperty("paymentMethod", "");
            String open = values.getProperty("opens", "");
            String close = values.getProperty("closes", "");
            String dateStyleRaw = values.getProperty("dateFormat", DateStyle.MEDIUM_DMY.name());
            String logoRaw = values.getProperty("receiptLogoBase64", "");
            GymLogo loadedLogo = logoRaw.isBlank() ? GymLogo.EMPTY : GymLogo.of(Base64.getDecoder().decode(logoRaw));
            return new WorkspaceSettings(
                    values.getProperty("gymName", ""),
                    values.getProperty("branch", ""),
                    values.getProperty("location", ""),
                    open.isEmpty() ? null : LocalTime.parse(open),
                    close.isEmpty() ? null : LocalTime.parse(close),
                    days,
                    method.isEmpty() ? null : Payment.Method.valueOf(method),
                    Boolean.parseBoolean(values.getProperty("renewalBadge", "true")),
                    values.getProperty("localeTag", DEFAULT_LOCALE),
                    values.getProperty("currencyCode", DEFAULT_CURRENCY),
                    values.getProperty("timeZoneId", DEFAULT_TIME_ZONE),
                    dateStyleRaw.isBlank() ? DateStyle.MEDIUM_DMY : DateStyle.valueOf(dateStyleRaw),
                    values.getProperty("gymPhone", ""),
                    values.getProperty("gymEmail", ""),
                    values.getProperty("taxId", ""),
                    values.getProperty("receiptPrefix", DEFAULT_RECEIPT_PREFIX),
                    values.getProperty("receiptFooter", ""),
                    loadedLogo);
        } catch (IllegalArgumentException | DateTimeParseException invalid) {
            throw new IOException("Workspace settings contain invalid values.", invalid);
        }
    }

    public void save(Path file) throws IOException {
        Properties values = new Properties();
        values.setProperty("gymName", gymName);
        values.setProperty("branch", branch);
        values.setProperty("location", location);
        values.setProperty("opens", opens == null ? "" : opens.toString());
        values.setProperty("closes", closes == null ? "" : closes.toString());
        values.setProperty("openDays", openDays.stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")));
        values.setProperty("paymentMethod", paymentMethod == null ? "" : paymentMethod.name());
        values.setProperty("renewalBadge", Boolean.toString(renewalBadge));
        values.setProperty("localeTag", localeTag);
        values.setProperty("currencyCode", currencyCode);
        values.setProperty("timeZoneId", timeZoneId);
        values.setProperty("dateFormat", dateFormat.name());
        values.setProperty("gymPhone", gymPhone);
        values.setProperty("gymEmail", gymEmail);
        values.setProperty("taxId", taxId);
        values.setProperty("receiptPrefix", receiptPrefix);
        values.setProperty("receiptFooter", receiptFooter);
        values.setProperty("receiptLogoBase64", logo.isEmpty() ? "" : Base64.getEncoder().encodeToString(logo.bytes()));
        Files.createDirectories(file.getParent());
        Path pending = Files.createTempFile(file.getParent(), "settings-", ".tmp");
        try {
            try (var output = Files.newOutputStream(pending)) {
                values.store(output, "GymStack workspace settings");
            }
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    public String hours(DayOfWeek day) {
        if (opens == null) return "Hours not set";
        return openDays.contains(day) ? opens + "–" + closes : "Closed";
    }

    private static String normalizeLocale(String tag) {
        if (tag == null || tag.isBlank()) return DEFAULT_LOCALE;
        Locale parsed = Locale.forLanguageTag(tag.strip().replace('_', '-'));
        if (parsed.getLanguage().isBlank()) {
            throw new IllegalArgumentException("Unsupported locale tag: " + tag);
        }
        return parsed.toLanguageTag();
    }

    private static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) return DEFAULT_CURRENCY;
        String clean = code.strip().toUpperCase(Locale.ROOT);
        Currency.getInstance(clean);
        return clean;
    }

    private static String normalizeZone(String zone) {
        if (zone == null || zone.isBlank()) return DEFAULT_TIME_ZONE;
        return ZoneId.of(zone.strip()).getId();
    }

    private static String normalizePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) return DEFAULT_RECEIPT_PREFIX;
        String clean = prefix.strip().toUpperCase(Locale.ROOT);
        if (!clean.matches("[A-Z0-9-]{2,8}")) {
            throw new IllegalArgumentException("Receipt prefix must be 2–8 letters, digits, or hyphens.");
        }
        return clean;
    }
}
