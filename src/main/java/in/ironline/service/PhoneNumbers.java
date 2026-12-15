package in.ironline.service;

import in.ironline.model.GymException;

import java.util.Locale;

/** Keeps local phone numbers as entered without guessing a country calling code. */
public final class PhoneNumbers {
    private PhoneNumbers() {}

    public static String normalize(String value, Locale locale) throws GymException {
        String clean = key(value, locale);
        if (clean == null) {
            throw new GymException("Enter 7 to 15 digits, including the country code after + for international numbers.");
        }
        return clean;
    }

    static String key(String value, Locale locale) {
        if (value == null) return null;
        String clean = value.strip().replaceAll("[().\\p{Z}\\s-]", "");
        // Quoted international numbers exported for spreadsheets can be imported again.
        if (clean.startsWith("'+")) clean = clean.substring(1);
        // Retain the established +91 alias for Indian workspaces with older ten-digit records.
        if (locale != null && "IN".equals(locale.getCountry()) && clean.matches("\\+91[0-9]{10}")) {
            return clean.substring(3);
        }
        if (clean.matches("\\+[1-9][0-9]{6,14}") || clean.matches("[0-9]{7,15}")) return clean;
        return null;
    }
}
