package io.lumen.launcher.core;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/** ResourceBundle based translations, English first, graceful fallback. */
public final class I18n {
    private static ResourceBundle bundle;
    private static Locale locale = Locale.ENGLISH;

    private I18n() {
    }

    public static synchronized void setLocale(String languageTag) {
        locale = languageTag == null || languageTag.isBlank() ? Locale.ENGLISH : Locale.forLanguageTag(languageTag);
        try {
            bundle = ResourceBundle.getBundle("i18n.messages", locale);
        } catch (MissingResourceException e) {
            bundle = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
        }
    }

    public static synchronized String t(String key, Object... args) {
        if (bundle == null) {
            setLocale("en");
        }
        String pattern;
        try {
            pattern = bundle.getString(key);
        } catch (MissingResourceException e) {
            pattern = key;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return MessageFormat.format(pattern, args);
    }

    public static Locale locale() {
        return locale;
    }

    public static String[] supportedLanguages() {
        return new String[]{"en", "de", "fr", "es", "pt-BR"};
    }
}
