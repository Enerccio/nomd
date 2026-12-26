package com.github.enerccio.nomd.domain;

import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The countries a user lives in or spends a day in: ISO 3166-1 alpha-2 codes ("SK", "JP"), named in a language. */
public final class Countries {

    private static final Set<String> CODES = Set.of(Locale.getISOCountries());

    private Countries() {
    }

    /** The code as stored: upper case, {@code null} for blank; an unknown code is refused. */
    public static String normalize(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String upper = code.strip().toUpperCase(Locale.ROOT);
        if (!CODES.contains(upper)) {
            throw new IllegalArgumentException("Not a country code (ISO 3166-1 alpha-2): " + code);
        }
        return upper;
    }

    /** The country's name in the language, {@code null} for none. */
    public static String name(String code, Locale language) {
        return code == null ? null : Locale.of("", code).getDisplayCountry(language);
    }

    /** The country proposed to a user who has not said theirs, by their language; {@code null} for one of many countries. */
    public static String proposed(Locale language) {
        // English is nomd's own language and that of many countries: its locale says nothing of the user
        if (!"en".equals(language.getLanguage()) && CODES.contains(language.getCountry())) {
            return language.getCountry();
        }
        return switch (language.getLanguage()) {
            case "sk" -> "SK";
            case "cs" -> "CZ";
            case "de" -> "DE";
            case "fr" -> "FR";
            case "es" -> "ES";
            case "it" -> "IT";
            case "ja" -> "JP";
            case "ko" -> "KR";
            default -> null;
        };
    }

    /** Every code, by its name in the language. */
    public static List<String> codes(Locale language) {
        Collator collator = Collator.getInstance(language);
        return Arrays.stream(Locale.getISOCountries())
                .sorted(Comparator.comparing(code -> name(code, language), collator))
                .toList();
    }
}
