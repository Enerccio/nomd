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

    /** The FTS5 query of the text, {@code null} when it has no words. */
    public static String of(String text, Mode mode) {
        List<String> words = words(text);
        if (words.isEmpty()) {
            return null;
        }
        List<String> terms = new ArrayList<>();
        for (String word : words) {
            // ANY: the whole word as well as the prefix, so "water" ranks Water above Watermelon
            terms.add(mode == Mode.ALL ? "\"" + word + "\"*" : "\"" + word + "\" OR \"" + word + "\"*");
        }
        return String.join(mode == Mode.ALL ? " " : " OR ", terms);
    }
}
