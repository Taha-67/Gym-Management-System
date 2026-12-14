package in.ironline.service;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/** Locale-backed message resolver prepared for future UI and document translations. */
public final class Messages {
    private static final String BUNDLE_NAME = "in.ironline.i18n.messages";
    private static final ResourceBundle.Control ROOT_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private Messages() {}

    public static String get(String key) {
        return get(key, Formats.locale());
    }

    public static String get(String key, Locale locale) {
        Locale target = locale == null ? Formats.INDIA : locale;
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE_NAME, target, ROOT_FALLBACK);
            if (bundle.containsKey(key)) return bundle.getString(key);
        } catch (MissingResourceException ignored) {
        }
        try {
            ResourceBundle fallback = ResourceBundle.getBundle(BUNDLE_NAME, Locale.ROOT, ROOT_FALLBACK);
            if (fallback.containsKey(key)) return fallback.getString(key);
        } catch (MissingResourceException ignored) {
        }
        return key;
    }

    public static String format(String key, Object... args) {
        return format(key, Formats.locale(), args);
    }

    public static String format(String key, Locale locale, Object... args) {
        String pattern = get(key, locale);
        return new MessageFormat(pattern, locale == null ? Formats.INDIA : locale).format(args);
    }
}
