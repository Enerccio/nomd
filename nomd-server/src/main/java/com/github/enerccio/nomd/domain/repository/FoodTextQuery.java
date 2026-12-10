package com.github.enerccio.nomd.domain.repository;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns what a user or the matcher typed into a query of the foods' full-text index (SQLite FTS5, see
 * {@code foods_fts} in the migration): words split as the index splits them (letters and digits; diacritics do not
 * matter), each a quoted prefix term (for {@link Mode#ANY} also the whole word, which then counts twice), so no input
 * is FTS5 syntax.
 */
public final class FoodTextQuery {

    /** How the words combine. */
    public enum Mode {
        /** Every word must be there: a search box. */
        ALL,
        /** Any word may be there, the best matches first: candidates for matching a name. */
        ANY
    }

    private FoodTextQuery() {
    }

    /** The words of the text, lower case, without diacritics, each once, in order. */
    public static List<String> words(String text) {
        if (text == null) {
            return List.of();
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        Set<String> words = new LinkedHashSet<>();
        for (String word : plain.split("[^\\p{L}\\p{N}]+")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return new ArrayList<>(words);
    }

    /**
     * The queries of every word but one, for a text of 2 to {@value #MAX_DROP_WORDS} words ({@link Mode#ALL}): what a
     * search tries when no food has every word. None for other texts.
     */
    public static List<String> withoutOneWord(String text) {
        List<String> words = words(text);
        List<String> queries = new ArrayList<>();
        if (words.size() < 2 || words.size() > MAX_DROP_WORDS) {
            return queries;
        }
        for (int i = 0; i < words.size(); i++) {
            List<String> rest = new ArrayList<>(words);
            rest.remove(i);
            queries.add(of(String.join(" ", rest), Mode.ALL));
        }
        return queries;
    }

    /** The most words {@link #withoutOneWord} leaves one out of. */
    public static final int MAX_DROP_WORDS = 6;

    /**
     * The start a word shares with its singular, for an English plural: "berries" → "berr" (berry, berries),
     * "tomatoes" → "tomato", "pancakes" → "pancake". A word of 3 letters or less, one ending in "ss" or "us" (glass,
     * hummus) and one with a digit before its "s" stay. As a prefix it finds the word too, so nothing is lost.
     */
    public static String singular(String word) {
        int n = word.length();
        if (n <= 3 || !word.endsWith("s") || Character.isDigit(word.charAt(n - 2))) {
            return word;
        }
        if (word.endsWith("ies") && n > 4) {
            return word.substring(0, n - 3);
        }
        if (word.endsWith("oes") && n > 4) {
            return word.substring(0, n - 2);
        }
        if (word.endsWith("ss") || word.endsWith("us")) {
            return word;
        }
        return word.substring(0, n - 1);
    }

    /** The FTS5 query of the text, {@code null} when it has no words. */
    public static String of(String text, Mode mode) {
        List<String> words = words(text);
        if (words.isEmpty()) {
            return null;
        }
        List<String> terms = new ArrayList<>();
        for (String word : words) {
            // the prefix of the singular, so "pancakes" finds Pancake as well; ANY: the whole word as well as the
            // prefix, so "water" ranks Water above Watermelon
            String prefix = singular(word);
            terms.add(mode == Mode.ALL ? "\"" + prefix + "\"*" : "\"" + word + "\" OR \"" + prefix + "\"*");
        }
        return String.join(mode == Mode.ALL ? " " : " OR ", terms);
    }
}
