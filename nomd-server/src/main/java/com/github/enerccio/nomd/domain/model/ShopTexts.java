package com.github.enerccio.nomd.domain.model;

import org.apache.commons.lang3.StringUtils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** The names of shops and the texts they print, in the form they are remembered by: case, accents and punctuation do not matter. */
public final class ShopTexts {

    public static final int MAX_SHOP = 64;
    public static final int MAX_TEXT = 128;

    /** The company's legal form is printed or not. */
    private static final Pattern LEGAL = Pattern.compile("(?i)[, ]+(s\\.? ?r\\.? ?o\\.?|spol\\. .*|a\\.? ?s\\.?|v\\.? ?o\\.? ?s\\.?|"
            + "k\\.? ?s\\.?|gmbh( & co\\.? kg)?|ag|kg|ohg|ltd\\.?|inc\\.?|llc|s\\.?a\\.?s?|s\\.?p\\.?a\\.?|s\\.?r\\.?l\\.?)$");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern OTHER = Pattern.compile("[^\\p{L}\\p{N}]+");
    /** Shorter texts must be the same: one letter makes another product of them. */
    private static final int MIN_SIMILAR = 8;

    private ShopTexts() {
    }

    /** The shop's name to compare, empty for none. */
    public static String shop(String name) {
        String text = name == null ? "" : LEGAL.matcher(name.strip()).replaceAll("");
        return StringUtils.left(plain(text), MAX_SHOP).strip();
    }

    /** The printed text to compare, empty for none. */
    public static String text(String printed) {
        return StringUtils.left(plain(printed), MAX_TEXT).strip();
    }

    private static String plain(String text) {
        if (text == null) {
            return "";
        }
        String bare = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return OTHER.matcher(Normalizer.normalize(bare, Normalizer.Form.NFKC)).replaceAll(" ").strip()
                .toUpperCase(Locale.ROOT);
    }

    /**
     * Whether two texts to compare are one text read slightly differently: a single letter apart, with the same digits
     * (they are sizes).
     */
    public static boolean similar(String one, String other) {
        String a = one.replace(" ", "");
        String b = other.replace(" ", "");
        return a.equals(b) || Math.min(a.length(), b.length()) >= MIN_SIMILAR
                && a.replaceAll("\\P{N}", "").equals(b.replaceAll("\\P{N}", ""))
                && StringUtils.getLevenshteinDistance(a, b, 1) >= 0;
    }
}
